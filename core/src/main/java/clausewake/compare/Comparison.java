package clausewake.compare;

import clausewake.compare.Report.Certainty;
import clausewake.compare.Report.DiffPart;
import clausewake.compare.Report.Effect;
import clausewake.compare.Report.EffectGroup;
import clausewake.compare.Report.Finding;
import clausewake.compare.Report.Kind;
import clausewake.compare.Report.PathStep;
import clausewake.compare.Report.Place;
import clausewake.compare.Report.ReferenceChange;
import clausewake.read.Contract;
import clausewake.read.Unit;
import clausewake.read.Word;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

/** Compares two contracts and traces what every change affects. */
public final class Comparison {
  private final Contract oldContract;
  private final Contract newContract;
  private final Side old;
  private final Side now;
  private final Matching matching;

  /** Words that differ, per old unit with a partner. An empty list means the same words. */
  private final Map<Integer, List<WordDiff.Piece>> pieces = new HashMap<>();

  private final Set<Integer> edited = new LinkedHashSet<>();
  private final List<Draft> drafts = new ArrayList<>();
  private final List<String> notices = new ArrayList<>();
  private int referencesUpdated;

  /** One version with its numbers, references and definitions. */
  private static final class Side {
    final List<Unit> units;
    final Map<String, Integer> byNumber = new HashMap<>();
    final List<Map<Integer, Reference>> references = new ArrayList<>();
    final Map<String, Definition> definitions = new LinkedHashMap<>();
    final Set<String> definedAgain = new TreeSet<>();

    Side(Contract contract) {
      units = contract.units();
      for (Unit u : units) {
        if (!u.number().isEmpty()) byNumber.putIfAbsent(u.number(), u.index());
        var found = new TreeMap<Integer, Reference>();
        for (Reference r : Reference.find(u)) found.put(r.word(), r);
        references.add(found);
      }
      for (Definition d : Definition.find(units)) {
        if (definitions.putIfAbsent(d.term(), d) != null) definedAgain.add(d.term());
      }
    }

    Place place(int unit, List<Word> words) {
      return new Place(unit, units.get(unit).label(), Boxes.lines(words));
    }
  }

  /** A finding before it has a rank. */
  private static final class Draft {
    Kind kind;
    int oldUnit = -1;
    int newUnit = -1;
    Certainty certainty;
    String title;
    String detail;
    int severity;
    List<String> reasons = List.of();
    Place old;
    Place now;
    List<DiffPart> diff = List.of();
    Place counterpart;
    ReferenceChange reference;
    final List<EffectGroup> effects = new ArrayList<>();

    int position() {
      return newUnit >= 0 ? newUnit : oldUnit;
    }
  }

  private Comparison(Contract oldContract, Contract newContract) {
    this.oldContract = oldContract;
    this.newContract = newContract;
    old = new Side(oldContract);
    now = new Side(newContract);
    matching = new Matching(old.units, now.units);
  }

  public static Report compare(Contract old, Contract now) {
    return new Comparison(old, now).run();
  }

  private Report run() {
    comparePairs();
    addUnpaired();
    checkReferences();
    traceDefinitions();
    reportCircles();
    reportDefinedAgain("old", old);
    reportDefinedAgain("new", now);
    return report();
  }

  private static Certainty certainty(boolean certain) {
    return certain ? Certainty.CERTAIN : Certainty.PLEASE_CHECK;
  }

  // Edits

  /** Words are equal when they read the same, or when both name the same clause. */
  private boolean same(int i, int a, int j, int b) {
    Reference x = old.references.get(i).get(a);
    Reference y = now.references.get(j).get(b);
    if (x != null && y != null && x.rest().equals(y.rest()) && !x.number().equals(y.number())) {
      Integer before = old.byNumber.get(x.number());
      Integer after = now.byNumber.get(y.number());
      if (before != null && after != null && matching.toNew[before] == after) return true;
    }
    return old.units.get(i).words().get(a).same(now.units.get(j).words().get(b));
  }

  private void comparePairs() {
    for (int i = 0; i < old.units.size(); i++) {
      int from = i;
      int j = matching.toNew[i];
      if (j < 0) continue;
      Unit before = old.units.get(i);
      Unit after = now.units.get(j);
      var found =
          WordDiff.compare(
              before.words().size(), after.words().size(), (a, b) -> same(from, a, j, b));
      pieces.put(i, found);
      if (found.stream().anyMatch(p -> !p.same())) {
        edited.add(i);
        addReworded(before, after, found);
      }
      if (matching.moved(i)) addMoved(before, after);
    }
  }

  private void addReworded(Unit before, Unit after, List<WordDiff.Piece> found) {
    var removed = new ArrayList<Word>();
    var added = new ArrayList<Word>();
    var diff = new ArrayList<DiffPart>();
    for (WordDiff.Piece p : found) {
      List<Word> was = before.words().subList(p.oldFrom(), p.oldTo());
      List<Word> is = after.words().subList(p.newFrom(), p.newTo());
      if (p.same()) {
        diff.add(new DiffPart(DiffPart.Change.SAME, text(is)));
        continue;
      }
      if (!was.isEmpty()) diff.add(new DiffPart(DiffPart.Change.REMOVED, text(was)));
      if (!is.isEmpty()) diff.add(new DiffPart(DiffPart.Change.ADDED, text(is)));
      removed.addAll(was);
      added.addAll(is);
    }
    var changed = new ArrayList<>(removed);
    changed.addAll(added);
    List<String> topics = Importance.topics(changed);
    boolean sure = matching.certain(before.index());

    var draft = draft(Kind.REWORDED, before.index(), after.index(), sure);
    draft.title = name(after.label()) + " was reworded";
    draft.detail =
        sure
            ? "Some words are different."
            : "These two clauses share only part of their words. Check whether this is the same clause.";
    draft.severity = topics.isEmpty() ? 40 : 85;
    draft.reasons = topics.stream().map(t -> "The changed words are about " + t + ".").toList();
    draft.old = old.place(before.index(), removed);
    draft.now = now.place(after.index(), added);
    draft.diff = diff;
  }

  private void addMoved(Unit before, Unit after) {
    var draft = draft(Kind.MOVED, before.index(), after.index(), matching.certain(before.index()));
    draft.title =
        before.label().equals(after.label())
            ? name(after.label()) + " is in another place"
            : name(before.label()) + " moved to " + after.label();
    draft.detail =
        edited.contains(before.index())
            ? "It was also reworded. See the separate finding."
            : "The words are the same.";
    draft.severity = 20;
    draft.old = old.place(before.index(), before.marker());
    draft.now = now.place(after.index(), after.marker());
  }

  private void addUnpaired() {
    for (Unit unit : old.units) {
      if (matching.toNew[unit.index()] >= 0) continue;
      Integer other = matching.counterpartOfOld(unit.index());
      var draft = draft(Kind.REMOVED, unit.index(), -1, other == null);
      draft.title = name(unit.label()) + " was removed";
      draft.detail =
          other == null
              ? "Nothing like it is in the new version."
              : "It may have been rewritten as the new "
                  + now.units.get(other).label()
                  + ". Compare the two.";
      if (other != null) draft.counterpart = now.place(other, now.units.get(other).words());
      unpaired(draft, unit, 80, 60);
      draft.old = old.place(unit.index(), unit.words());
      draft.diff = List.of(new DiffPart(DiffPart.Change.REMOVED, unit.text()));
    }
    for (Unit unit : now.units) {
      if (matching.toOld[unit.index()] >= 0) continue;
      Integer other = matching.counterpartOfNew(unit.index());
      var draft = draft(Kind.ADDED, -1, unit.index(), other == null);
      draft.title = name(unit.label()) + " is new";
      draft.detail =
          other == null
              ? "Nothing like it is in the old version."
              : "It may be a rewritten form of the old "
                  + old.units.get(other).label()
                  + ". Compare the two.";
      if (other != null) draft.counterpart = old.place(other, old.units.get(other).words());
      unpaired(draft, unit, 75, 55);
      draft.now = now.place(unit.index(), unit.words());
      draft.diff = List.of(new DiffPart(DiffPart.Change.ADDED, unit.text()));
    }
  }

  private static void unpaired(Draft draft, Unit unit, int important, int ordinary) {
    List<String> topics = Importance.topics(unit.words());
    boolean heading = unit.kind() == Unit.Kind.HEADING;
    draft.severity = heading ? 30 : topics.isEmpty() ? ordinary : important;
    if (!heading) draft.reasons = topics.stream().map(t -> "It is about " + t + ".").toList();
  }

  private Draft draft(Kind kind, int oldUnit, int newUnit, boolean certain) {
    var draft = new Draft();
    draft.kind = kind;
    draft.oldUnit = oldUnit;
    draft.newUnit = newUnit;
    draft.certainty = certainty(certain);
    drafts.add(draft);
    return draft;
  }

  private static String name(String label) {
    return Character.isLowerCase(label.charAt(0)) ? "The " + label : label;
  }

  private static String text(List<Word> words) {
    return words.stream().map(Word::text).collect(Collectors.joining(" "));
  }

  // References

  private void checkReferences() {
    pieces.forEach(
        (i, found) -> {
          int j = matching.toNew[i];
          for (WordDiff.Piece p : found) {
            if (!p.same()) continue;
            for (int k = 0; k < p.oldTo() - p.oldFrom(); k++) {
              Reference x = old.references.get(i).get(p.oldFrom() + k);
              Reference y = now.references.get(j).get(p.newFrom() + k);
              if (x != null && y != null) checkReference(i, x, j, y);
            }
          }
        });
  }

  private void checkReference(int i, Reference x, int j, Reference y) {
    Integer before = old.byNumber.get(x.number());
    Integer after = now.byNumber.get(y.number());
    if (before == null && after == null) {
      notices.add(
          now.units.get(j).label()
              + " refers to clause "
              + y.number()
              + ", but neither version has such a clause.");
      return;
    }
    int expected = before == null ? -1 : matching.toNew[before];
    if (after != null && after == expected) {
      if (!x.number().equals(y.number())) referencesUpdated++;
      return;
    }

    boolean certain = matching.certain(i);
    if (before != null) {
      certain &=
          expected >= 0 ? matching.certain(before) : matching.counterpartOfOld(before) == null;
    }
    if (after != null) {
      int origin = matching.toOld[after];
      certain &= origin >= 0 ? matching.certain(origin) : matching.counterpartOfNew(after) == null;
    }
    List<Word> oldWords = old.units.get(i).words().subList(x.from(), x.word() + 1);
    List<Word> newWords = now.units.get(j).words().subList(y.from(), y.word() + 1);
    String shown = "clause " + y.number();
    String label = now.units.get(j).label();

    var draft = draft(Kind.REFERENCE, i, j, certain);
    draft.severity = 100;
    draft.old = old.place(i, oldWords);
    draft.now = now.place(j, newWords);
    // The old clause and the one in its place are perhaps two forms of the same clause.
    boolean replaced =
        before != null && after != null && after.equals(matching.counterpartOfOld(before));
    String movedTo = expected < 0 ? null : now.units.get(expected).label();
    if (after == null) {
      draft.title = name(label) + " says \"" + shown + "\", but there is no such clause now";
    } else if (before == null) {
      draft.title = name(label) + " says \"" + shown + "\", which did not exist before";
    } else if (replaced) {
      draft.title = name(label) + " refers to \"" + shown + "\", which was rewritten or replaced";
    } else {
      draft.title =
          name(label) + " still says \"" + shown + "\", but that is a different clause now";
    }
    draft.detail =
        before == null
            ? "The old version had no such clause."
            : replaced
                ? "Check whether that clause still says what this reference needs."
                : movedTo == null
                    ? "The clause it used to mean was removed."
                    : "The clause it used to mean is " + movedTo + " now.";
    draft.reasons =
        List.of(
            certain
                ? "The words did not change, but their effect did."
                : "The words did not change, but their effect may have.");
    draft.reference =
        new ReferenceChange(
            shown,
            before == null ? null : old.place(before, old.units.get(before).words()),
            after == null ? null : now.place(after, now.units.get(after).words()),
            movedTo,
            before == null || replaced ? List.of() : causes(before, expected));
  }

  /** Which changes gave the clause another number, or took it away. */
  private List<String> causes(int before, int expected) {
    if (expected < 0) return List.of("The old " + old.units.get(before).label() + " was removed.");
    if (matching.moved(before)) {
      return List.of(
          "The old "
              + old.units.get(before).label()
              + " moved to "
              + now.units.get(expected).label()
              + ".");
    }
    var causes = new ArrayList<String>();
    // Compare level by level: 5 with 6 first, then 5.1 with 6.2.
    for (int i = before, j = expected;
        i >= 0 && j >= 0;
        i = old.units.get(i).parent(), j = now.units.get(j).parent()) {
      String last = old.units.get(i).number().replaceAll(".*\\.", "");
      if (last.equals(now.units.get(j).number().replaceAll(".*\\.", ""))) continue;
      for (int n = 0; n < j; n++) {
        if (now.units.get(n).parent() != now.units.get(j).parent() || !numbered(now, n)) continue;
        int origin = matching.toOld[n];
        if (origin < 0)
          causes.add("The new " + now.units.get(n).label() + " was inserted before it.");
        else if (matching.moved(origin)) {
          causes.add("The old " + old.units.get(origin).label() + " was moved in front of it.");
        }
      }
      for (int o = 0; o < i; o++) {
        if (old.units.get(o).parent() != old.units.get(i).parent() || !numbered(old, o)) continue;
        if (matching.toNew[o] < 0) {
          causes.add("The old " + old.units.get(o).label() + " before it was removed.");
        } else if (matching.moved(o)) {
          causes.add("The old " + old.units.get(o).label() + " before it was moved away.");
        }
      }
    }
    return causes;
  }

  private static boolean numbered(Side side, int unit) {
    return !side.units.get(unit).number().isEmpty();
  }

  // Definitions

  private void traceDefinitions() {
    var terms = new TreeSet<>(old.definitions.keySet());
    terms.addAll(now.definitions.keySet());
    var oldUses = uses(old, terms);
    var newUses = uses(now, terms);
    for (String term : terms) {
      Definition before = old.definitions.get(term);
      Definition after = now.definitions.get(term);
      String change =
          before == null
              ? "added"
              : after == null ? "removed" : differs(before, after) ? "changed" : null;
      if (change == null) continue;
      EffectGroup group = trace(term, change, oldUses, newUses);
      Draft cause = causeOf(before, after);
      cause.effects.add(group);
      int n = group.count();
      if (n > 0) {
        cause.severity = Math.max(cause.severity, 90);
        cause.reasons = new ArrayList<>(cause.reasons);
        cause.reasons.add(
            "It affects "
                + n
                + (n == 1 ? " other clause" : " other clauses")
                + " through \""
                + term
                + "\".");
      }
      if (change.equals("changed")) cause.title = "The meaning of \"" + term + "\" changed";
      if (change.equals("removed")) cause.title = "The definition of \"" + term + "\" was removed";
      if (change.equals("added")) cause.title = "\"" + term + "\" has a definition now";
    }
  }

  private static List<Map<String, List<Definition.Use>>> uses(Side side, Set<String> terms) {
    return side.units.stream().map(u -> Definition.uses(u, terms)).toList();
  }

  private boolean differs(Definition before, Definition after) {
    return WordDiff.compare(
            before.to() - before.from(),
            after.to() - after.from(),
            (a, b) -> same(before.unit(), before.from() + a, after.unit(), after.from() + b))
        .stream()
        .anyMatch(p -> !p.same());
  }

  /** The finding about the clause that holds the definition. */
  private Draft causeOf(Definition before, Definition after) {
    for (Draft d : drafts) {
      if (d.kind == Kind.MOVED || d.kind == Kind.REFERENCE) continue;
      if (after != null && d.newUnit == after.unit()) return d;
    }
    for (Draft d : drafts) {
      if (d.kind == Kind.MOVED || d.kind == Kind.REFERENCE) continue;
      if (before != null && d.oldUnit == before.unit()) return d;
    }
    throw new IllegalStateException("a definition changed in a clause that did not");
  }

  private EffectGroup trace(
      String root,
      String change,
      List<Map<String, List<Definition.Use>>> oldUses,
      List<Map<String, List<Definition.Use>>> newUses) {
    var direct = new ArrayList<Effect>();
    var indirect = new ArrayList<Effect>();
    var changedToo = new ArrayList<String>();
    var paths = new HashMap<String, List<PathStep>>();
    paths.put(root, List.of(step(root, null, newUses)));
    var reached = new TreeSet<Integer>();
    if (now.definitions.containsKey(root)) reached.add(now.definitions.get(root).unit());
    var queue = new ArrayDeque<String>(List.of(root));
    while (!queue.isEmpty()) {
      String term = queue.poll();
      for (int j = 0; j < now.units.size(); j++) {
        List<Definition.Use> uses = newUses.get(j).getOrDefault(term, List.of());
        if (uses.isEmpty() || now.units.get(j).kind() == Unit.Kind.HEADING) continue;
        for (Definition d : now.definitions.values()) {
          if (d.unit() != j || paths.containsKey(d.term())) continue;
          if (uses.stream().noneMatch(u -> u.from() > d.from() && u.from() < d.to())) continue;
          var path = new ArrayList<>(paths.get(term));
          path.add(step(d.term(), term, newUses));
          paths.put(d.term(), path);
          queue.add(d.term());
        }
        if (!reached.add(j)) continue;
        int i = matching.toOld[j];
        if (i < 0 || edited.contains(i)) {
          changedToo.add(now.units.get(j).label());
          continue;
        }
        var effect =
            new Effect(
                certainty(matching.certain(i)),
                now.units.get(j).label(),
                old.place(i, words(old, i, oldUses.get(i).getOrDefault(term, List.of()))),
                now.place(j, words(now, j, uses)),
                paths.get(term));
        (term.equals(root) ? direct : indirect).add(effect);
      }
    }
    Comparator<Effect> important =
        Comparator.comparingInt(
            e -> -Importance.topics(now.units.get(e.now().unit()).words()).size());
    direct.sort(important.thenComparingInt(e -> e.now().unit()));
    indirect.sort(important.thenComparingInt(e -> e.now().unit()));
    return new EffectGroup(root, change, direct, indirect, changedToo);
  }

  /** A definition on the way, with the place where it uses the term before it. */
  private PathStep step(
      String term, String through, List<Map<String, List<Definition.Use>>> newUses) {
    boolean inOld = !now.definitions.containsKey(term);
    Side side = inOld ? old : now;
    Definition d = side.definitions.get(term);
    List<Word> words = side.units.get(d.unit()).words();
    List<Word> shown =
        through == null
            ? words.subList(d.from(), d.to())
            : words(
                side,
                d.unit(),
                newUses.get(d.unit()).get(through).stream()
                    .filter(u -> u.from() > d.from() && u.from() < d.to())
                    .toList());
    return new PathStep(term, inOld, side.place(d.unit(), shown));
  }

  private static List<Word> words(Side side, int unit, List<Definition.Use> uses) {
    var words = new ArrayList<Word>();
    for (Definition.Use u : uses)
      words.addAll(side.units.get(unit).words().subList(u.from(), u.to()));
    return words;
  }

  private void reportCircles() {
    var uses = uses(now, now.definitions.keySet());
    var dependsOn = new HashMap<String, Set<String>>();
    for (Definition d : now.definitions.values()) {
      uses.get(d.unit())
          .forEach(
              (term, places) -> {
                if (places.stream().anyMatch(u -> u.from() > d.from() && u.from() < d.to())) {
                  dependsOn.computeIfAbsent(d.term(), t -> new TreeSet<>()).add(term);
                }
              });
    }
    for (List<String> circle : Definition.circles(dependsOn)) {
      // A definition may repeat its own term. That is clumsy, but not a circle between definitions.
      if (circle.size() < 2) continue;
      notices.add(
          "These definitions depend on each other in a circle: " + String.join(", ", circle) + ".");
    }
  }

  private void reportDefinedAgain(String version, Side side) {
    for (String term : side.definedAgain) {
      notices.add(
          "\""
              + term
              + "\" is defined more than once in the "
              + version
              + " version. Only the first definition was followed.");
    }
  }

  // Report

  private Report report() {
    drafts.sort(
        Comparator.comparingInt((Draft d) -> -d.severity).thenComparingInt(Draft::position));
    var findings = new ArrayList<Finding>();
    for (Draft d : drafts) {
      findings.add(
          new Finding(
              findings.size() + 1,
              d.kind,
              d.certainty,
              d.title,
              d.detail,
              List.copyOf(d.reasons),
              d.old,
              d.now,
              d.counterpart,
              d.diff,
              d.reference,
              List.copyOf(d.effects)));
    }
    int unchanged = 0;
    int renumbered = 0;
    for (int i = 0; i < old.units.size(); i++) {
      int j = matching.toNew[i];
      if (j < 0 || edited.contains(i)) continue;
      unchanged++;
      if (!matching.moved(i) && !old.units.get(i).number().equals(now.units.get(j).number())) {
        renumbered++;
      }
    }
    int certain = 0;
    int certainEffects = 0;
    int effects = 0;
    for (Finding f : findings) {
      if (f.certainty() == Certainty.CERTAIN) certain++;
      for (EffectGroup g : f.effects()) {
        effects += g.count();
        for (Effect e : g.direct()) if (e.certainty() == Certainty.CERTAIN) certainEffects++;
        for (Effect e : g.indirect()) if (e.certainty() == Certainty.CERTAIN) certainEffects++;
      }
    }
    return new Report(
        document(oldContract),
        document(newContract),
        new Report.Summary(
            unchanged,
            renumbered,
            referencesUpdated,
            certain,
            findings.size() - certain,
            certainEffects,
            effects - certainEffects),
        Collections.unmodifiableList(findings),
        List.copyOf(notices));
  }

  private static Report.Document document(Contract contract) {
    var units =
        contract.units().stream()
            .map(
                u -> {
                  var words = new ArrayList<>(u.marker());
                  words.addAll(u.words());
                  return new Report.Passage(
                      u.index(), u.kind(), u.label(), u.text(), Boxes.lines(words));
                })
            .toList();
    return new Report.Document(contract.pages(), units, contract.setAside(), contract.notices());
  }
}
