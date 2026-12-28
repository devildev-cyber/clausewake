package clausewake.compare;

import clausewake.read.Unit;
import clausewake.read.Word;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A mention of another clause, such as "clause 5.2".
 *
 * @param word index of the word that holds the number
 * @param from index of the first word to highlight, usually the word "clause"
 * @param number the clause number as written
 * @param rest what is written directly behind the number, such as "(b),"
 */
record Reference(int word, int from, String number, String rest) {
  private static final Pattern INTRODUCTION = Pattern.compile("[(\"']*[Cc]lauses?");
  private static final Pattern NUMBER =
      Pattern.compile("(\\d{1,3}(?:\\.\\d{1,3}){0,4})((?:\\([a-z]+\\))*[.,;:)\"']*)");

  static List<Reference> find(Unit unit) {
    var found = new ArrayList<Reference>();
    List<Word> words = unit.words();
    for (int i = 0; i + 1 < words.size(); i++) {
      if (!INTRODUCTION.matcher(words.get(i).plain()).matches()) continue;
      int next = i + 1;
      int from = i;
      while (next < words.size()) {
        Matcher number = NUMBER.matcher(words.get(next).plain());
        if (!number.matches()) break;
        if (!elsewhere(words, next + 1)) {
          found.add(new Reference(next, from, number.group(1), number.group(2)));
        }
        // Lists: "clauses 4.1, 4.2 and 5".
        boolean comma = number.group(2).endsWith(",");
        next++;
        if (next < words.size() && words.get(next).plain().matches("and|or")) next++;
        else if (!comma) break;
        from = next;
      }
    }
    return found;
  }

  /** "clause 5 of the Master Agreement" names a clause in another document. */
  private static boolean elsewhere(List<Word> words, int next) {
    if (next + 2 >= words.size() || !words.get(next).plain().equals("of")) return false;
    String article = words.get(next + 1).plain();
    String noun = words.get(next + 2).plain();
    return article.matches("[A-Z].*")
        || (article.matches("the|that|its|their|a|an|any")
            && !noun.matches("(agreement|contract|Agreement|Contract)[.,;]?"));
  }
}
