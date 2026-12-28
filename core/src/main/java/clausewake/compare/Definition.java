package clausewake.compare;

import clausewake.read.Unit;
import clausewake.read.Word;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * A defined term, written as {@code "Fees" means ...}.
 *
 * @param unit index of the unit that contains it
 * @param from first word of the definition, the quoted term
 * @param to one past the last word
 */
record Definition(String term, int unit, int from, int to) {

  static List<Definition> find(List<Unit> units) {
    var found = new ArrayList<Definition>();
    for (Unit unit : units) {
      List<Word> words = unit.words();
      int open = -1;
      String term = null;
      int start = 0;
      for (int i = 0; i < words.size(); i++) {
        String text = words.get(i).plain();
        if (text.startsWith("\"")) open = i;
        if (open < 0 || !text.endsWith("\"") || (open == i && text.length() < 3)) {
          if (i - open > 6) open = -1;
          continue;
        }
        if (defines(words, i + 1) && startsSentence(words, open)) {
          if (term != null) found.add(new Definition(term, unit.index(), start, open));
          term = phrase(words, open, i);
          start = open;
        }
        open = -1;
      }
      if (term != null) found.add(new Definition(term, unit.index(), start, words.size()));
    }
    return found;
  }

  private static boolean startsSentence(List<Word> words, int at) {
    return at == 0 || words.get(at - 1).plain().matches(".*[.;:]");
  }

  private static boolean defines(List<Word> words, int at) {
    if (at >= words.size()) return false;
    String text = words.get(at).plain();
    if (text.matches("means|mean|includes")) return true;
    return text.equals("has")
        && at + 2 < words.size()
        && words.get(at + 1).plain().equals("the")
        && words.get(at + 2).plain().equals("meaning");
  }

  private static String phrase(List<Word> words, int from, int to) {
    var text = new StringBuilder();
    for (int i = from; i <= to; i++) {
      if (i > from) text.append(' ');
      text.append(words.get(i).plain());
    }
    return text.toString().replace("\"", "").replaceAll("[.,;:]$", "");
  }

  /** One place where a term is used. */
  record Use(int from, int to) {}

  /**
   * Find every use of the terms in a unit. Where terms overlap the longest wins, so "Late Amount
   * Notice" is not a use of "Late Amount".
   */
  static Map<String, List<Use>> uses(Unit unit, Collection<String> terms) {
    var ordered = new ArrayList<>(new TreeSet<>(terms));
    ordered.sort(Comparator.comparingInt((String t) -> -t.split(" ").length));
    List<Word> words = unit.words();
    var text = new ArrayList<String>();
    for (Word w : words) text.add(w.plain().replaceAll("^[(\"'\\[]+|[)\"'\\],.;:!?]+$", ""));
    var taken = new boolean[words.size()];
    var uses = new HashMap<String, List<Use>>();
    for (String term : ordered) {
      String[] parts = term.split(" ");
      for (int i = 0; i + parts.length <= words.size(); i++) {
        if (!matches(parts, i, words, text, taken)) continue;
        for (int k = 0; k < parts.length; k++) taken[i + k] = true;
        uses.computeIfAbsent(term, t -> new ArrayList<>()).add(new Use(i, i + parts.length));
      }
    }
    return uses;
  }

  private static boolean matches(
      String[] parts, int at, List<Word> words, List<String> text, boolean[] taken) {
    for (int k = 0; k < parts.length; k++) {
      String word = text.get(at + k);
      boolean last = k == parts.length - 1;
      if (taken[at + k]) return false;
      if (!word.equals(parts[k]) && !(last && word.equals(parts[k] + "'s"))) return false;
      // A full stop or comma inside the phrase means that these are two phrases.
      if (!last && !words.get(at + k).plain().endsWith(word)) return false;
    }
    return true;
  }

  /** Terms whose definitions depend on each other in a circle. Each circle is listed once. */
  static List<List<String>> circles(Map<String, Set<String>> dependsOn) {
    var circles = new ArrayList<List<String>>();
    var known = new HashSet<Set<String>>();
    for (String start : new TreeSet<>(dependsOn.keySet())) {
      List<String> circle = wayBack(start, dependsOn);
      if (!circle.isEmpty() && known.add(Set.copyOf(circle))) circles.add(circle);
    }
    return circles;
  }

  /** The shortest circle through a term, or an empty list. */
  private static List<String> wayBack(String start, Map<String, Set<String>> dependsOn) {
    var before = new HashMap<String, String>();
    var queue = new ArrayDeque<String>(List.of(start));
    while (!queue.isEmpty()) {
      String term = queue.poll();
      for (String next : new TreeSet<>(dependsOn.getOrDefault(term, Set.of()))) {
        if (next.equals(start)) {
          var circle = new ArrayList<String>();
          for (String t = term; t != null; t = before.get(t)) circle.addFirst(t);
          return circle;
        }
        if (!before.containsKey(next)) {
          before.put(next, term);
          queue.add(next);
        }
      }
    }
    return List.of();
  }
}
