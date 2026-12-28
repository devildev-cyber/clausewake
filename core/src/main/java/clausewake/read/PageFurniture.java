package clausewake.read;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Finds headers, footers and page numbers: the same text in the same place on many pages. */
final class PageFurniture {
  private static final int EDGE = 2;

  private PageFurniture() {}

  static List<Line> remove(List<Line> lines, int pages, List<Contract.SetAside> setAside) {
    var byPage = new HashMap<Integer, List<Line>>();
    for (Line line : lines) byPage.computeIfAbsent(line.page(), p -> new ArrayList<>()).add(line);

    var edge = new HashSet<Line>();
    for (List<Line> page : byPage.values()) {
      // Before and after the largest gaps is where furniture lives, but the first and last lines
      // are enough.
      for (int i = 0; i < Math.min(EDGE, page.size()); i++) {
        edge.add(page.get(i));
        edge.add(page.get(page.size() - 1 - i));
      }
    }
    Map<String, Set<Integer>> seen = new HashMap<>();
    for (Line line : edge) seen.computeIfAbsent(key(line), k -> new HashSet<>()).add(line.page());

    int needed = Math.max(2, Math.min(3, pages));
    var body = new ArrayList<Line>();
    for (Line line : lines) {
      if (edge.contains(line) && seen.get(key(line)).size() >= needed) {
        setAside.add(
            new Contract.SetAside(
                line.page(),
                line.text(),
                "repeated at the edge of the pages",
                line.words().stream().flatMap(w -> w.boxes().stream()).toList()));
      } else {
        body.add(line);
      }
    }
    return body;
  }

  private static String key(Line line) {
    return Math.round(line.baseline() / 2) + " " + line.text().replaceAll("\\d+", "#");
  }
}
