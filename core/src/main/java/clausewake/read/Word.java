package clausewake.read;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

/**
 * One word with its place on the page.
 *
 * @param text what is shown to the reader of a report
 * @param joined true when the word was put together from two lines at a hyphen, so that nobody
 *     knows whether the hyphen belongs to the word
 * @param boxes one box, or two for a joined word
 */
public record Word(String text, boolean joined, List<Box> boxes) {

  public Word {
    boxes = List.copyOf(boxes);
  }

  /** The text with typographic variants removed: ligatures, curly quotes, long dashes. */
  public String plain() {
    return plain(text);
  }

  public static String plain(String text) {
    String t = Normalizer.normalize(text, Normalizer.Form.NFKC);
    var out = new StringBuilder(t.length());
    for (int i = 0; i < t.length(); i++) {
      char c = t.charAt(i);
      switch (c) {
        case '\u2018', '\u2019', '\u201A', '\u2032' -> out.append('\'');
        case '\u201C', '\u201D', '\u201E', '\u00AB', '\u00BB', '\u2033' -> out.append('"');
        case '\u2010', '\u2011', '\u2012', '\u2013', '\u2014', '\u2212' -> out.append('-');
        case '\u00AD', '\u200B', '\uFEFF' -> {}
        default -> out.append(c);
      }
    }
    return out.toString();
  }

  /** True when two words read the same. Line breaks and typography make no difference. */
  public boolean same(Word other) {
    String a = plain();
    String b = other.plain();
    if (a.equals(b)) return true;
    return (joined || other.joined) && a.replace("-", "").equals(b.replace("-", ""));
  }

  /** A rough key for counting shared words: no case, punctuation or hyphens. */
  public String key() {
    return plain().toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}%$\u20AC\u00A3.]|\\.+$", "");
  }
}
