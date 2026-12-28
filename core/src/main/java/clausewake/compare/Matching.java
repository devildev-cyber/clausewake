package clausewake.compare;

import clausewake.read.Unit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Decides which unit in the new version is the same unit as one in the old version.
 *
 * <p>Wording comes first. Position and numbering only settle what wording leaves open. All pairs
 * are chosen together, so that a good pair is not lost to an earlier, slightly better one.
 */
final class Matching {
  /** Below this, two texts share so little that position must not bring them together. */
  private static final double SOME_WORDS = 0.2;

  /** What wording and position must reach together before two units are treated as a pair. */
  private static final double ENOUGH = 0.42;

  /** An unmatched unit names its best counterpart when they share at least this much. */
  private static final double WORTH_A_LOOK = 0.35;

  final int[] toNew;
  final int[] toOld;

  private final boolean[] certain;
  private final boolean[] moved;
  private final Map<Integer, Integer> counterpartOfOld = new HashMap<>();
  private final Map<Integer, Integer> counterpartOfNew = new HashMap<>();
  private final List<Unit> old;
  private final List<Unit> now;

  Matching(List<Unit> old, List<Unit> now) {
    this.old = old;
    this.now = now;
    toNew = filled(old.size());
    toOld = filled(now.size());
    certain = new boolean[old.size()];
    moved = new boolean[old.size()];
    pairIdentical();
    pairDefinitions();
    pairSimilar();
    findMoves();
  }

  private static int[] filled(int size) {
    var a = new int[size];
    Arrays.fill(a, -1);
    return a;
  }

  /** False when a person should check whether these two really are the same clause. */
  boolean certain(int oldIndex) {
    return certain[oldIndex];
  }

  boolean moved(int oldIndex) {
    return moved[oldIndex];
  }

  /**
   * For an old unit without a partner: a new unit without a partner that may replace it, or null.
   */
  Integer counterpartOfOld(int index) {
    return counterpartOfOld.get(index);
  }

  /** The same for a new unit. */
  Integer counterpartOfNew(int index) {
    return counterpartOfNew.get(index);
  }

  private void pair(int i, int j, boolean sure) {
    toNew[i] = j;
    toOld[j] = i;
    certain[i] = sure;
  }

  private static String signature(Unit unit) {
    String label = unit.kind() == Unit.Kind.SECTION ? unit.label() : "";
    String text = String.join(" ", Wording.masked(unit)).replace("-", "");
    return unit.kind() + " " + label + " " + text;
  }

  private void pairIdentical() {
    var before = unique(old);
    var after = unique(now);
    before.forEach(
        (text, i) -> {
          int j = after.getOrDefault(text, -1);
          if (i >= 0 && j >= 0) pair(i, j, true);
        });
  }

  /** Text to index, or -1 when the text occurs more than once. */
  private static Map<String, Integer> unique(List<Unit> units) {
    var found = new HashMap<String, Integer>();
    for (Unit u : units) found.merge(signature(u), u.index(), (a, b) -> -1);
    return found;
  }

  /** A clause that defines a term is the clause that defines it, however much was rewritten. */
  private void pairDefinitions() {
    var before = byTerm(old);
    var after = byTerm(now);
    before.forEach(
        (term, i) -> {
          int j = after.getOrDefault(term, -1);
          if (i >= 0 && j >= 0 && toNew[i] < 0 && toOld[j] < 0) pair(i, j, true);
        });
  }

  private static Map<String, Integer> byTerm(List<Unit> units) {
    var found = new HashMap<String, Integer>();
    for (Definition d : Definition.find(units)) {
      if (d.from() == 0) found.merge(d.term(), d.unit(), (a, b) -> -1);
    }
    return found;
  }

  private void pairSimilar() {
    int[] rows = open(toNew);
    int[] columns = open(toOld);
    if (rows.length == 0 || columns.length == 0) return;
    var wording = new Wording(old, now);
    var a = Arrays.stream(rows).mapToObj(i -> wording.profile(old.get(i))).toList();
    var b = Arrays.stream(columns).mapToObj(j -> wording.profile(now.get(j))).toList();
    boolean[] steady = inOrder();

    var alike = new double[rows.length][columns.length];
    var place = new double[rows.length][columns.length];
    var value = new double[rows.length][columns.length];
    for (int r = 0; r < rows.length; r++) {
      for (int c = 0; c < columns.length; c++) {
        Unit x = old.get(rows[r]);
        Unit y = now.get(columns[c]);
        if (x.kind() != y.kind()) continue;
        double s = wording.similarity(a.get(r), b.get(c));
        // There is one title and one opening text, and the name of a schedule says which one it is.
        if (x.kind() == Unit.Kind.OPENING) s = 1;
        if (x.number().isEmpty() != y.number().isEmpty()) continue;
        if (x.kind() == Unit.Kind.HEADING && x.number().isEmpty()) s = 1;
        if (x.kind() == Unit.Kind.SECTION && x.label().equals(y.label())) s = Math.max(s, 0.7);
        alike[r][c] = s;
        place[r][c] = place(x, y, steady);
        double total = s + place[r][c];
        if (s >= SOME_WORDS && total >= ENOUGH) value[r][c] = total;
      }
    }
    int[] chosen = Assignment.best(value);
    for (int r = 0; r < rows.length; r++) {
      int c = chosen[r];
      if (c < 0) continue;
      double rival = 0;
      for (int k = 0; k < columns.length; k++) if (k != c) rival = Math.max(rival, value[r][k]);
      for (int k = 0; k < rows.length; k++) if (k != r) rival = Math.max(rival, value[k][c]);
      boolean clear = value[r][c] - rival >= 0.15;
      double needed = place[r][c] >= 0.15 ? 0.5 : 0.65;
      pair(rows[r], columns[c], clear && alike[r][c] >= needed);
    }
    findCounterparts(rows, columns, alike, place);
  }

  /**
   * A clause that was rewritten from scratch shares no words with its old form, but it stands in
   * the same place. A clause that was replaced by another one looks exactly like that. Only a
   * person can tell, so both stay unpaired and point to each other.
   *
   * <p>A partner that is itself unclear does not rule a counterpart out: "nothing like it" would
   * then be more certain than the pair it depends on.
   */
  private void findCounterparts(int[] rows, int[] columns, double[][] alike, double[][] place) {
    var bestOfOld = new HashMap<Integer, Double>();
    var bestOfNew = new HashMap<Integer, Double>();
    for (int r = 0; r < rows.length; r++) {
      for (int c = 0; c < columns.length; c++) {
        int i = rows[r];
        int j = columns[c];
        boolean samePlace = place[r][c] >= 0.2;
        if (toNew[i] >= 0 && toOld[j] >= 0) continue;
        if (toNew[i] >= 0 && certain[i] || toOld[j] >= 0 && certain[toOld[j]]) continue;
        if (old.get(i).kind() != now.get(j).kind()) continue;
        if (alike[r][c] < WORTH_A_LOOK && !samePlace) continue;
        double s = alike[r][c] + place[r][c];
        if (toNew[i] < 0 && s > bestOfOld.getOrDefault(i, 0.0)) {
          bestOfOld.put(i, s);
          counterpartOfOld.put(i, j);
        }
        if (toOld[j] < 0 && s > bestOfNew.getOrDefault(j, 0.0)) {
          bestOfNew.put(j, s);
          counterpartOfNew.put(j, i);
        }
      }
    }
  }

  private static int[] open(int[] partner) {
    var free = new ArrayList<Integer>();
    for (int i = 0; i < partner.length; i++) if (partner[i] < 0) free.add(i);
    return free.stream().mapToInt(Integer::intValue).toArray();
  }

  /** How well position and numbering agree, from 0 to 0.25. */
  private double place(Unit x, Unit y, boolean[] steady) {
    double place = 0;
    int before = x.index() - 1;
    while (before >= 0 && !steady[before]) before--;
    int beforeNew = y.index() - 1;
    while (beforeNew >= 0 && !steadyNew(beforeNew, steady)) beforeNew--;
    if ((before < 0 ? -1 : toNew[before]) == beforeNew) place += 0.075;
    int after = x.index() + 1;
    while (after < old.size() && !steady[after]) after++;
    int afterNew = y.index() + 1;
    while (afterNew < now.size() && !steadyNew(afterNew, steady)) afterNew++;
    if ((after < old.size() ? toNew[after] : now.size()) == afterNew) place += 0.075;
    if (!x.number().isEmpty() && x.number().equals(y.number())) place += 0.05;
    if (x.parent() >= 0 && toNew[x.parent()] >= 0 && toNew[x.parent()] == y.parent()) place += 0.05;
    return place;
  }

  private boolean steadyNew(int j, boolean[] steady) {
    return toOld[j] >= 0 && steady[toOld[j]];
  }

  /** Marks the longest run of pairs that are in the same order in both versions. */
  private boolean[] inOrder() {
    var paired = new ArrayList<Integer>();
    for (int i = 0; i < toNew.length; i++) if (toNew[i] >= 0) paired.add(i);
    var keep = new boolean[old.size()];
    for (int i : longestRun(paired)) keep[i] = true;
    return keep;
  }

  private List<Integer> longestRun(List<Integer> olds) {
    var tails = new ArrayList<Integer>();
    var previous = new HashMap<Integer, Integer>();
    for (int i : olds) {
      int low = 0;
      int high = tails.size();
      while (low < high) {
        int middle = (low + high) >>> 1;
        if (toNew[tails.get(middle)] < toNew[i]) low = middle + 1;
        else high = middle;
      }
      if (low > 0) previous.put(i, tails.get(low - 1));
      if (low == tails.size()) tails.add(i);
      else tails.set(low, i);
    }
    var run = new ArrayList<Integer>();
    Integer at = tails.isEmpty() ? null : tails.getLast();
    while (at != null) {
      run.addFirst(at);
      at = previous.get(at);
    }
    return run;
  }

  /**
   * A unit moved when it belongs to another heading now, or when it changed places with its
   * neighbours. Clauses that travel with their heading did not move themselves.
   */
  private void findMoves() {
    var families = new HashMap<Integer, List<Integer>>();
    for (int i = 0; i < toNew.length; i++) {
      if (toNew[i] < 0 || old.get(i).kind() == Unit.Kind.OPENING) continue;
      int parent = old.get(i).parent();
      int parentNow = now.get(toNew[i]).parent();
      boolean together =
          parent < 0 ? parentNow < 0 : toNew[parent] >= 0 && toNew[parent] == parentNow;
      if (together) families.computeIfAbsent(parent, k -> new ArrayList<>()).add(i);
      else if (!renamedParent(parent, parentNow)) moved[i] = true;
    }
    for (List<Integer> family : families.values()) {
      var steady = longestRun(family);
      for (int i : family) if (!steady.contains(i)) moved[i] = true;
    }
  }

  /** The heading was replaced by another one, but the clauses below it stayed where they were. */
  private boolean renamedParent(int parent, int parentNow) {
    if (parent < 0 || parentNow < 0 || toNew[parent] >= 0 || toOld[parentNow] >= 0) return false;
    return old.get(parent).number().equals(now.get(parentNow).number());
  }
}
