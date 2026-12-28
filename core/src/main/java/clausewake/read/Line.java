package clausewake.read;

import java.util.List;
import java.util.stream.Collectors;

/** Words that share a baseline. */
record Line(int page, float baseline, float size, List<Word> words) {

  Line {
    words = List.copyOf(words);
  }

  String text() {
    return words.stream().map(Word::text).collect(Collectors.joining(" "));
  }

  float left() {
    return words.getFirst().boxes().getFirst().x();
  }
}
