package clausewake.compare;

import clausewake.read.Unit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/**
 * Compares units by the words they share. Rare words count more than common ones: "Supplier" is in
 * half of all clauses and says little, "insurance" says a lot.
 */
final class Wording {
  private final Map<String, Double> weight = new HashMap<>();

  /** Words and pairs of words, with how often each occurs. */
  record Profile(Map<String, Integer> count, double total) {}

  Wording(List<Unit> old, List<Unit> now) {
    var in = new HashMap<String, Integer>();
    double documents = old.size() + now.size();
    for (List<Unit> units : List.of(old, now)) {
      for (Unit u : units) for (String t : new HashSet<>(tokens(u))) in.merge(t, 1, Integer::sum);
    }
    in.forEach((token, n) -> weight.put(token, Math.log(1 + documents / n)));
  }

  /** The words with clause references masked, because renumbering changes them. */
  static List<String> masked(Unit unit) {
    var numbers = new HashSet<Integer>();
    for (Reference r : Reference.find(unit)) numbers.add(r.word());
    var out = new ArrayList<String>();
    for (int i = 0; i < unit.words().size(); i++) {
      String key = numbers.contains(i) ? "#" : unit.words().get(i).key();
      if (!key.isEmpty()) out.add(key);
    }
    return out;
  }

  private static List<String> tokens(Unit unit) {
    List<String> words = masked(unit);
    var tokens = new ArrayList<>(words);
    for (int i = 1; i < words.size(); i++) tokens.add(words.get(i - 1) + " " + words.get(i));
    return tokens;
  }

  /**
   * A pair of words counts less than a single word, because rewording often keeps the words and
   * changes their order.
   */
  private static final double PAIR = 0.25;

  private double weight(String token) {
    return weight.get(token) * (token.indexOf(' ') < 0 ? 1 : PAIR);
  }

  Profile profile(Unit unit) {
    var count = new HashMap<String, Integer>();
    double total = 0;
    for (String t : tokens(unit)) {
      count.merge(t, 1, Integer::sum);
      total += weight(t);
    }
    return new Profile(count, total);
  }

  /** From 0, nothing in common, to 1, the same words in the same pairs. */
  double similarity(Profile a, Profile b) {
    if (a.total == 0 || b.total == 0) return 0;
    Profile small = a.count.size() <= b.count.size() ? a : b;
    Profile large = small == a ? b : a;
    double shared = 0;
    for (var e : small.count.entrySet()) {
      int n = Math.min(e.getValue(), large.count.getOrDefault(e.getKey(), 0));
      if (n > 0) shared += n * weight(e.getKey());
    }
    return 2 * shared / (a.total + b.total);
  }
}
