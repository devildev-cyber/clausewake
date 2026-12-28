package clausewake.compare;

import java.util.ArrayList;
import java.util.List;

/** Finds which words were kept, removed and added. */
final class WordDiff {

  /** Words that are equal in both versions have the same length on both sides. */
  record Piece(boolean same, int oldFrom, int oldTo, int newFrom, int newTo) {}

  /** Decides whether word i of the old text reads the same as word j of the new one. */
  interface Same {
    boolean test(int i, int j);
  }

  private WordDiff() {}

  static List<Piece> compare(int oldSize, int newSize, Same same) {
    int start = 0;
    while (start < oldSize && start < newSize && same.test(start, start)) start++;
    int endA = oldSize;
    int endB = newSize;
    while (endA > start && endB > start && same.test(endA - 1, endB - 1)) {
      endA--;
      endB--;
    }
    int n = endA - start;
    int m = endB - start;
    var length = new int[n + 1][m + 1];
    for (int i = n - 1; i >= 0; i--) {
      for (int j = m - 1; j >= 0; j--) {
        length[i][j] =
            same.test(start + i, start + j)
                ? length[i + 1][j + 1] + 1
                : Math.max(length[i + 1][j], length[i][j + 1]);
      }
    }
    var pieces = new ArrayList<Piece>();
    add(pieces, true, 0, start, 0, start);
    int i = 0;
    int j = 0;
    while (i < n || j < m) {
      if (i < n && j < m && same.test(start + i, start + j)) {
        add(pieces, true, start + i, start + i + 1, start + j, start + j + 1);
        i++;
        j++;
      } else if (j >= m || (i < n && length[i + 1][j] >= length[i][j + 1])) {
        add(pieces, false, start + i, start + i + 1, start + j, start + j);
        i++;
      } else {
        add(pieces, false, start + i, start + i, start + j, start + j + 1);
        j++;
      }
    }
    add(pieces, true, endA, oldSize, endB, newSize);
    return pieces;
  }

  private static void add(List<Piece> pieces, boolean same, int a, int b, int c, int d) {
    if (a == b && c == d) return;
    if (!pieces.isEmpty() && pieces.getLast().same == same) {
      Piece last = pieces.removeLast();
      pieces.add(new Piece(same, last.oldFrom, b, last.newFrom, d));
    } else {
      pieces.add(new Piece(same, a, b, c, d));
    }
  }
}
