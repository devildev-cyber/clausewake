package clausewake.read;

import java.util.List;

/**
 * A contract as read from a PDF.
 *
 * @param pages page sizes in points
 * @param setAside text that belongs to no unit, with the reason
 * @param notices what a person should know about how well the file could be read
 */
public record Contract(
    List<Page> pages, List<Unit> units, List<SetAside> setAside, List<String> notices) {

  public record Page(float width, float height) {}

  public record SetAside(int page, String text, String reason, List<Box> boxes) {}

  public Contract {
    pages = List.copyOf(pages);
    units = List.copyOf(units);
    setAside = List.copyOf(setAside);
    notices = List.copyOf(notices);
  }
}
