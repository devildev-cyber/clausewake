package clausewake.read;

/** A rectangle on a page, in points from the top left corner. Pages are counted from 1. */
public record Box(int page, float x, float y, float width, float height) {

  public float right() {
    return x + width;
  }

  public float bottom() {
    return y + height;
  }

  /** The smallest box around both. They must be on the same page. */
  public Box around(Box other) {
    if (page != other.page) throw new IllegalArgumentException("boxes on different pages");
    float left = Math.min(x, other.x);
    float top = Math.min(y, other.y);
    return new Box(
        page,
        left,
        top,
        Math.max(right(), other.right()) - left,
        Math.max(bottom(), other.bottom()) - top);
  }
}
