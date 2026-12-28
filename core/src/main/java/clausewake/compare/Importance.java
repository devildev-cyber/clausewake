package clausewake.compare;

import clausewake.read.Word;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Says whether words are about something that usually matters most: money, time, duties, limits.
 */
final class Importance {
  private record Topic(String name, Pattern words) {}

  private static final List<Topic> TOPICS =
      List.of(
          new Topic(
              "money or payment",
              Pattern.compile(
                  "(?i)[$\u20AC\u00A3].*|\\d.*%|percent|pays?|paid|payments?|fees?|prices?|interest|"
                      + "charges?|costs?|discounts?|refunds?|deposits?")),
          new Topic(
              "a time limit or date",
              Pattern.compile(
                  "(?i)days?|weeks?|months?|years?|hours?|deadlines?|january|february|march|april|june|"
                      + "july|august|september|october|november|december|immediately")),
          new Topic("a number", Pattern.compile("\\d[\\d,.]*")),
          new Topic(
              "a duty or permission",
              Pattern.compile(
                  "(?i)must|shall|may|will|not|never|cannot|only|unless|except|without|neither|nor|no")),
          new Topic(
              "liability or ending the contract",
              Pattern.compile(
                  "(?i)liab(le|ility)|limit(s|ed)?|unlimited|indemnif(y|ies)|terminat(e|es|ion)|"
                      + "breach|damages?|loss(es)?|exclusive")));

  private Importance() {}

  /** The topics found, in the order above. An empty list means ordinary wording. */
  static List<String> topics(List<Word> words) {
    var found = new ArrayList<String>();
    for (Topic topic : TOPICS) {
      for (Word word : words) {
        String text = word.plain().replaceAll("^[(\"'\\[]+|[)\"'\\],.;:!?]+$", "");
        if (topic.words.matcher(text).matches()) {
          found.add(topic.name);
          break;
        }
      }
    }
    return found;
  }
}
