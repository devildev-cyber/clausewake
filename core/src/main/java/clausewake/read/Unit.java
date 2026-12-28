package clausewake.read;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * A piece of the contract that is compared as a whole.
 *
 * @param index position in the document
 * @param number the clause number without a final dot, or an empty string
 * @param label how a report names this unit, such as "5.2" or "Schedule A"
 * @param parent index of the enclosing unit, or -1
 * @param marker the words that hold the number, empty when there is none
 * @param words the text without the number
 */
public record Unit(
    int index,
    Kind kind,
    String number,
    String label,
    int parent,
    List<Word> marker,
    List<Word> words) {

  public enum Kind {
    /** Text between the title and the first clause, usually the parties. */
    OPENING,
    /** A numbered line that only names the clauses below it, or the title of the contract. */
    HEADING,
    CLAUSE,
    /** A schedule or the signatures. */
    SECTION
  }

  public Unit {
    marker = List.copyOf(marker);
    words = List.copyOf(words);
  }

  public String text() {
    return words.stream().map(Word::text).collect(Collectors.joining(" "));
  }

  /** The number of the enclosing clause, if this one has a compound number. */
  static Optional<String> parentNumber(String number) {
    int dot = number.lastIndexOf('.');
    return dot < 0 ? Optional.empty() : Optional.of(number.substring(0, dot));
  }
}
