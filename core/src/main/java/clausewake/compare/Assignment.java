package clausewake.compare;

import java.util.Arrays;

/** Chooses pairs so that the sum of their values is as large as possible (Hungarian method). */
final class Assignment {

  private Assignment() {}

  /**
   * @param value value of pairing row i with column j; zero means that they must not be paired
   * @return for each row its column, or -1
   */
  static int[] best(double[][] value) {
    int rows = value.length;
    int columns = rows == 0 ? 0 : value[0].length;
    int n = Math.max(rows, columns);
    // Rows and columns are counted from 1 here; 0 is a helper.
    var u = new double[n + 1];
    var v = new double[n + 1];
    var rowOf = new int[n + 1];
    var way = new int[n + 1];
    for (int i = 1; i <= n; i++) {
      rowOf[0] = i;
      int column = 0;
      var least = new double[n + 1];
      Arrays.fill(least, Double.POSITIVE_INFINITY);
      var used = new boolean[n + 1];
      do {
        used[column] = true;
        int row = rowOf[column];
        double delta = Double.POSITIVE_INFINITY;
        int next = 0;
        for (int j = 1; j <= n; j++) {
          if (used[j]) continue;
          double cost = row <= rows && j <= columns ? -value[row - 1][j - 1] : 0;
          double reduced = cost - u[row] - v[j];
          if (reduced < least[j]) {
            least[j] = reduced;
            way[j] = column;
          }
          if (least[j] < delta) {
            delta = least[j];
            next = j;
          }
        }
        for (int j = 0; j <= n; j++) {
          if (used[j]) {
            u[rowOf[j]] += delta;
            v[j] -= delta;
          } else {
            least[j] -= delta;
          }
        }
        column = next;
      } while (rowOf[column] != 0);
      do {
        int previous = way[column];
        rowOf[column] = rowOf[previous];
        column = previous;
      } while (column != 0);
    }
    var result = new int[rows];
    Arrays.fill(result, -1);
    for (int j = 1; j <= columns; j++) {
      int i = rowOf[j];
      if (i >= 1 && i <= rows && value[i - 1][j - 1] > 0) result[i - 1] = j - 1;
    }
    return result;
  }
}
