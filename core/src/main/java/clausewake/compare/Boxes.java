package clausewake.compare;

import clausewake.read.Box;
import clausewake.read.Word;
import java.util.ArrayList;
import java.util.List;

final class Boxes {

  private Boxes() {}

  /** Boxes of neighbouring words on one line, joined into one box per line. */
  static List<Box> lines(List<Word> words) {
    var lines = new ArrayList<Box>();
    for (Word word : words) {
      for (Box box : word.boxes()) {
        Box last = lines.isEmpty() ? null : lines.getLast();
        boolean sameLine =
            last != null
                && last.page() == box.page()
                && Math.abs(last.y() - box.y()) < box.height() / 2
                && box.x() >= last.x();
        if (sameLine) lines.set(lines.size() - 1, last.around(box));
        else lines.add(box);
      }
    }
    return lines;
  }
}
