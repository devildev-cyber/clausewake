package clausewake.read;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

/** Collects characters with their positions and puts them together into words and lines. */
final class LineExtractor extends PDFTextStripper {

  private final List<Contract.Page> pages = new ArrayList<>();
  private final List<Line> lines = new ArrayList<>();
  private final List<Contract.SetAside> setAside = new ArrayList<>();
  private final List<Integer> withoutText = new ArrayList<>();
  private final List<Integer> withColumns = new ArrayList<>();
  private final List<TextPosition> characters = new ArrayList<>();

  List<Contract.Page> pages() {
    return pages;
  }

  List<Line> lines() {
    return lines;
  }

  List<Contract.SetAside> setAside() {
    return setAside;
  }

  List<Integer> pagesWithoutText() {
    return withoutText;
  }

  List<Integer> pagesWithColumns() {
    return withColumns;
  }

  @Override
  protected void processTextPosition(TextPosition text) {
    characters.add(text);
  }

  @Override
  public void processPage(PDPage page) throws IOException {
    characters.clear();
    super.processPage(page);
    var size = page.getCropBox();
    boolean sideways = page.getRotation() % 180 != 0;
    pages.add(
        sideways
            ? new Contract.Page(size.getHeight(), size.getWidth())
            : new Contract.Page(size.getWidth(), size.getHeight()));

    var direction = new HashMap<Float, Integer>();
    for (TextPosition c : characters) {
      if (!blank(c)) direction.merge(c.getDir(), 1, Integer::sum);
    }
    if (direction.isEmpty()) {
      withoutText.add(getCurrentPageNo());
      return;
    }
    float main =
        direction.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
    var upright = new ArrayList<TextPosition>();
    var turned = new ArrayList<TextPosition>();
    for (TextPosition c : characters) (c.getDir() == main ? upright : turned).add(c);

    List<Line> found = assemble(upright);
    lines.addAll(found);
    if (looksLikeColumns(found)) withColumns.add(getCurrentPageNo());
    if (turned.stream().anyMatch(c -> !blank(c))) {
      var text = new StringBuilder();
      turned.forEach(c -> text.append(c.getUnicode()));
      setAside.add(
          new Contract.SetAside(
              getCurrentPageNo(),
              text.toString().strip(),
              "written in another direction",
              List.of()));
    }
  }

  private static boolean blank(TextPosition c) {
    return c.getUnicode() == null || c.getUnicode().isBlank();
  }

  private List<Line> assemble(List<TextPosition> characters) {
    var sorted = new ArrayList<>(characters);
    sorted.removeIf(c -> c.getUnicode() == null);
    sorted.sort(Comparator.comparingDouble(TextPosition::getYDirAdj));
    var rows = new ArrayList<List<TextPosition>>();
    float baseline = 0;
    for (TextPosition c : sorted) {
      if (rows.isEmpty() || c.getYDirAdj() - baseline > 0.4f * size(c)) {
        rows.add(new ArrayList<>());
        baseline = c.getYDirAdj();
      }
      rows.getLast().add(c);
    }
    var result = new ArrayList<Line>();
    for (List<TextPosition> row : rows) {
      row.sort(Comparator.comparingDouble(TextPosition::getXDirAdj));
      List<Word> words = words(row);
      if (words.isEmpty()) continue;
      float size = (float) row.stream().mapToDouble(LineExtractor::size).max().orElseThrow();
      result.add(new Line(getCurrentPageNo(), row.getFirst().getYDirAdj(), size, words));
    }
    return result;
  }

  private List<Word> words(List<TextPosition> row) {
    var words = new ArrayList<Word>();
    var text = new StringBuilder();
    Box box = null;
    TextPosition previous = null;
    for (TextPosition c : row) {
      // Some programs print a character twice, slightly shifted, to make it look bold.
      if (previous != null
          && !blank(c)
          && c.getUnicode().equals(previous.getUnicode())
          && Math.abs(c.getXDirAdj() - previous.getXDirAdj()) < 0.1f * size(c)) continue;
      boolean gap =
          previous != null
              && c.getXDirAdj() - previous.getXDirAdj() - previous.getWidthDirAdj()
                  > 0.2f * size(c);
      if ((gap || blank(c)) && box != null) {
        words.add(new Word(text.toString(), false, List.of(box)));
        text.setLength(0);
        box = null;
      }
      previous = c;
      if (blank(c)) continue;
      text.append(c.getUnicode());
      float size = size(c);
      var around =
          new Box(
              getCurrentPageNo(),
              c.getXDirAdj(),
              c.getYDirAdj() - 0.8f * size,
              c.getWidthDirAdj(),
              1.05f * size);
      box = box == null ? around : box.around(around);
    }
    if (box != null) words.add(new Word(text.toString(), false, List.of(box)));
    return words;
  }

  /** The printed size. PDFBox also offers one, but cuts it down to a whole number. */
  private static float size(TextPosition c) {
    float size = c.getTextMatrix().getScalingFactorY();
    return size > 0 ? size : 1;
  }

  /** Several lines in a row with a wide gap in the same place, away from the left edge. */
  private static boolean looksLikeColumns(List<Line> lines) {
    var gaps = new HashMap<Integer, Integer>();
    for (Line line : lines) {
      List<Word> words = line.words();
      for (int i = 2; i < words.size(); i++) {
        float from = words.get(i - 1).boxes().getFirst().right();
        float to = words.get(i).boxes().getFirst().x();
        if (to - from > 2 * line.size()) gaps.merge(Math.round(to / 6), 1, Integer::sum);
      }
    }
    return gaps.values().stream().anyMatch(n -> n >= 5);
  }
}
