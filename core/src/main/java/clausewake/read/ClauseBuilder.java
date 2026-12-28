package clausewake.read;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Cuts lines into units.
 *
 * <p>A line that starts with a number is not always a new clause: "within / 30 days" and "clause /
 * 5.2" break across lines too. A number starts a clause when it continues the numbering and the
 * layout agrees.
 */
final class ClauseBuilder {
  private static final Pattern NUMBER = Pattern.compile("\\d{1,3}(\\.\\d{1,3}){0,4}\\.?");
  private static final Pattern SECTION =
      Pattern.compile("^(Schedule|Annex|Appendix|Exhibit)\\s+[A-Z0-9]{1,3}\\b.*");
  private static final Pattern SIGNATURES =
      Pattern.compile("^(Signed|Executed|IN WITNESS|In witness|Signatures?)\\b.*");
  private static final Set<String> REFERENCE_WORDS =
      Set.of("clause", "clauses", "section", "sections", "and", "or", "to", "paragraph", "article");

  private final List<String> notices;
  private final List<Draft> drafts = new ArrayList<>();
  private float leading;
  private float bodySize;

  private static final class Draft {
    Unit.Kind kind;
    String number;
    final List<Word> marker = new ArrayList<>();
    final List<Line> lines = new ArrayList<>();
  }

  ClauseBuilder(List<String> notices) {
    this.notices = notices;
  }

  List<Unit> build(List<Line> lines) {
    leading = leading(lines);
    bodySize = middleSize(lines);
    String current = "";
    boolean inSection = false;
    Line previous = null;
    for (Line line : lines) {
      boolean gap = gapBetween(previous, line);
      boolean ended = previous == null || endsSentence(previous.text());

      if (ended && gap && startsSection(line)) {
        add(Unit.Kind.SECTION, "", List.of(), line);
        inSection = true;
      } else {
        String number =
            inSection ? null : clauseNumber(line, current, gap, ended || headingBefore());
        if (number != null) {
          add(Unit.Kind.CLAUSE, number, List.of(line.words().getFirst()), withoutFirst(line));
          current = number;
        } else if (drafts.isEmpty()) {
          boolean title = line.size() > 1.15f * bodySize;
          add(title ? Unit.Kind.HEADING : Unit.Kind.OPENING, "", List.of(), line);
        } else if (endsTitle(line)) {
          add(Unit.Kind.OPENING, "", List.of(), line);
        } else {
          drafts.getLast().lines.add(line);
        }
      }
      previous = line;
    }
    return finish(vocabulary(lines));
  }

  /** The title is printed larger than the text that follows it. */
  private boolean endsTitle(Line line) {
    Draft last = drafts.getLast();
    return last.kind == Unit.Kind.HEADING && line.size() <= 1.15f * bodySize;
  }

  private void add(Unit.Kind kind, String number, List<Word> marker, Line line) {
    var draft = new Draft();
    draft.kind = kind;
    draft.number = number;
    draft.marker.addAll(marker);
    draft.lines.add(line);
    drafts.add(draft);
  }

  private static Line withoutFirst(Line line) {
    return new Line(
        line.page(), line.baseline(), line.size(), line.words().subList(1, line.words().size()));
  }

  /**
   * The distance between two lines of the same paragraph: the smallest one that occurs regularly.
   * The most common one can be the distance between paragraphs, when most clauses are short.
   */
  private static float leading(List<Line> lines) {
    var count = new HashMap<Integer, Integer>();
    int total = 0;
    for (int i = 1; i < lines.size(); i++) {
      Line a = lines.get(i - 1);
      Line b = lines.get(i);
      if (a.page() != b.page() || b.baseline() - a.baseline() < 0.9f * b.size()) continue;
      count.merge(Math.round((b.baseline() - a.baseline()) * 2), 1, Integer::sum);
      total++;
    }
    int regular = Math.max(2, total / 30);
    return count.entrySet().stream()
            .filter(e -> e.getValue() >= regular)
            .mapToInt(Map.Entry::getKey)
            .min()
            .orElse(0)
        / 2f;
  }

  private static float middleSize(List<Line> lines) {
    return (float)
        lines.stream()
            .mapToDouble(Line::size)
            .sorted()
            .skip(lines.size() / 2)
            .findFirst()
            .orElse(0);
  }

  private boolean gapBetween(Line previous, Line line) {
    if (previous == null || previous.page() != line.page()) return true;
    float distance = line.baseline() - previous.baseline();
    if (distance > 1.2f * leading) return true;
    // When no clause is longer than one line, the smallest distance is already the one between
    // paragraphs. Lines of one paragraph are rarely this far apart. In a double-spaced contract the
    // answer is wrong, and the other signs have to decide.
    return leading > 1.55f * line.size();
  }

  private static boolean endsSentence(String text) {
    return Word.plain(text).matches(".*[.;:!?][\"')]*$");
  }

  /** True right after a one-line numbered unit without a full stop, which is probably a heading. */
  private boolean headingBefore() {
    if (drafts.isEmpty()) return true;
    Draft last = drafts.getLast();
    return last.kind == Unit.Kind.OPENING
        || last.kind == Unit.Kind.HEADING
        || (last.kind == Unit.Kind.CLAUSE
            && last.number.indexOf('.') < 0
            && last.lines.size() == 1);
  }

  private static boolean startsSection(Line line) {
    String text = line.text();
    return SIGNATURES.matcher(text).matches()
        || (SECTION.matcher(text).matches() && line.words().size() <= 8 && !endsSentence(text));
  }

  private String clauseNumber(Line line, String current, boolean gap, boolean ended) {
    List<Word> words = line.words();
    if (words.size() < 2 || !NUMBER.matcher(words.getFirst().text()).matches()) return null;
    String number = words.getFirst().text().replaceAll("\\.$", "");
    if (!drafts.isEmpty()) {
      String before =
          drafts.getLast().lines.getLast().words().isEmpty()
              ? ""
              : drafts.getLast().lines.getLast().words().getLast().key();
      if (!ended && REFERENCE_WORDS.contains(before)) return null;
    }
    boolean hanging = space(words, 1) > Math.max(0.65f * line.size(), 1.4f * usualSpace(words));
    int layout = (gap ? 1 : 0) + (hanging ? 1 : 0) + (ended ? 1 : 0);
    if (follows(current, number)) return layout >= 2 ? number : null;
    if (layout == 3 && after(current, number)) {
      notices.add(
          current.isEmpty()
              ? "The numbering starts at " + number + "."
              : "The numbering jumps from " + current + " to " + number + ".");
      return number;
    }
    return null;
  }

  /** The space in front of a word. */
  private static float space(List<Word> words, int at) {
    return words.get(at).boxes().getFirst().x() - words.get(at - 1).boxes().getLast().right();
  }

  /**
   * The middle one of the other spaces in the line. It is wide in some fonts and justified text.
   */
  private static float usualSpace(List<Word> words) {
    if (words.size() < 3) return 0;
    var spaces = new ArrayList<Float>();
    for (int i = 2; i < words.size(); i++) spaces.add(space(words, i));
    spaces.sort(null);
    return spaces.get(spaces.size() / 2);
  }

  /** True when a number can come directly after another in ordinary numbering. */
  static boolean follows(String current, String number) {
    if (current.isEmpty()) return number.equals("1") || number.equals("1.1");
    if (number.equals(current + ".1")) return true;
    String base = current;
    while (true) {
      int dot = base.lastIndexOf('.');
      String prefix = base.substring(0, dot + 1);
      String next = prefix + (Integer.parseInt(base.substring(dot + 1)) + 1);
      if (number.equals(next) || number.equals(next + ".1")) return true;
      if (dot < 0) return false;
      base = base.substring(0, dot);
    }
  }

  private static boolean after(String current, String number) {
    if (current.isEmpty()) return true;
    String[] a = current.split("\\.");
    String[] b = number.split("\\.");
    for (int i = 0; i < Math.min(a.length, b.length); i++) {
      int order = Integer.compare(Integer.parseInt(a[i]), Integer.parseInt(b[i]));
      if (order != 0) return order < 0;
    }
    return a.length < b.length;
  }

  private static Set<String> vocabulary(List<Line> lines) {
    var words = new HashSet<String>();
    for (Line line : lines) for (Word w : line.words()) words.add(w.key());
    for (Line line : lines) {
      for (Word w : line.words()) if (w.plain().contains("-")) words.add(bare(w.plain()));
    }
    return words;
  }

  private static String bare(String text) {
    return text.toLowerCase(java.util.Locale.ROOT).replaceAll("^\\W+|\\W+$", "");
  }

  private List<Unit> finish(Set<String> vocabulary) {
    var units = new ArrayList<Unit>();
    var byNumber = new HashMap<String, Integer>();
    for (int i = 0; i < drafts.size(); i++) {
      Draft d = drafts.get(i);
      List<Word> words = join(d.lines, vocabulary);
      Unit.Kind kind = d.kind;
      boolean hasChildren =
          i + 1 < drafts.size() && drafts.get(i + 1).number.startsWith(d.number + ".");
      if (kind == Unit.Kind.CLAUSE
          && hasChildren
          && words.size() <= 12
          && !words.isEmpty()
          && !endsSentence(words.getLast().text())) kind = Unit.Kind.HEADING;
      String label =
          switch (kind) {
            case OPENING -> "opening text";
            case HEADING, CLAUSE -> d.number.isEmpty() ? "title" : d.number;
            case SECTION -> sectionLabel(words);
          };
      int parent = Unit.parentNumber(d.number).map(p -> byNumber.getOrDefault(p, -1)).orElse(-1);
      if (!d.number.isEmpty()) byNumber.put(d.number, i);
      units.add(new Unit(i, kind, d.number, label, parent, d.marker, words));
    }
    return units;
  }

  private static String sectionLabel(List<Word> words) {
    String text = words.getFirst().plain();
    if (SIGNATURES.matcher(text).matches()) return "signature block";
    return words.size() > 1 ? text + " " + words.get(1).plain().replaceAll("\\W+$", "") : text;
  }

  /** Put the lines of a unit together and close words that were split at a line end. */
  private static List<Word> join(List<Line> lines, Set<String> vocabulary) {
    var words = new ArrayList<Word>();
    for (Line line : lines) {
      for (int i = 0; i < line.words().size(); i++) {
        Word word = line.words().get(i);
        if (i == 0 && !words.isEmpty() && splitsHere(words.getLast(), word)) {
          Word first = words.removeLast();
          String stem = first.text().substring(0, first.text().length() - 1);
          String kept = first.text() + word.text();
          boolean hyphenKnown = vocabulary.contains(bare(Word.plain(kept)));
          var boxes = new ArrayList<>(first.boxes());
          boxes.addAll(word.boxes());
          words.add(new Word(hyphenKnown ? kept : stem + word.text(), true, boxes));
        } else {
          words.add(word);
        }
      }
    }
    return words;
  }

  private static boolean splitsHere(Word end, Word start) {
    String a = Word.plain(end.text() + "|");
    return (a.matches(".*\\p{L}-\\|") || end.text().endsWith("\u00AD"))
        && Character.isLowerCase(start.text().charAt(0));
  }
}
