package clausewake.compare;

import clausewake.read.Box;
import clausewake.read.Contract;
import clausewake.read.Unit;
import clausewake.read.Word;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/** Contracts from plain text, without a PDF. */
final class Texts {

  private Texts() {}

  static List<Word> words(String text) {
    var words = new ArrayList<Word>();
    for (String w : text.split(" ")) {
      words.add(new Word(w, false, List.of(new Box(1, 10 * words.size(), 0, 9, 10))));
    }
    return words;
  }

  /** Every line is "number text". A number without a dot makes a heading. */
  static Contract contract(String... clauses) {
    var units = new ArrayList<Unit>();
    var byNumber = new HashMap<String, Integer>();
    for (String clause : clauses) {
      String[] parts = clause.split(" ", 2);
      String number = parts[0];
      int dot = number.lastIndexOf('.');
      int parent = dot < 0 ? -1 : byNumber.getOrDefault(number.substring(0, dot), -1);
      byNumber.put(number, units.size());
      units.add(
          new Unit(
              units.size(),
              dot < 0 ? Unit.Kind.HEADING : Unit.Kind.CLAUSE,
              number,
              number,
              parent,
              words(number),
              words(parts[1])));
    }
    return new Contract(List.of(new Contract.Page(600, 800)), units, List.of(), List.of());
  }
}
