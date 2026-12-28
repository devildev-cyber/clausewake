package clausewake.compare;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import clausewake.read.Unit;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PartsTest {

  private static Unit unit(String text) {
    return Texts.contract("1.1 " + text).units().getFirst();
  }

  private static List<String> references(String text) {
    return Reference.find(unit(text)).stream().map(r -> r.number() + r.rest()).toList();
  }

  @Test
  void findsReferences() {
    assertEquals(List.of("5.1"), references("Under clause 5.1 the price is fixed."));
    assertEquals(
        List.of("5.1,", "6", "7.2(b)."), references("See clauses 5.1, 6 and 7.2(b). Done."));
    assertEquals(
        List.of("4.2,", "5.1"), references("Clause 4.2, together with clause 5.1 applies."));
    assertEquals(List.of("3"), references("The limit in clause 3 of this agreement applies."));
    assertEquals(List.of("3"), references("The limit in clause 3 of the agreement applies."));
    assertEquals(
        List.of(), references("See clause 3 of the Master Terms and clause 4 of Schedule B."));
    assertEquals(List.of(), references("If one clause is invalid, 30 days remain."));
  }

  @Test
  void findsDefinitions() {
    var units =
        Texts.contract(
                "1.1 \"Late Amount\" means money that is late. \"Day\" means a day of 24 hours.",
                "1.2 The word \"means\" is explained in \"Terms\" elsewhere.")
            .units();
    var found = Definition.find(units);
    assertEquals(List.of("Late Amount", "Day"), found.stream().map(Definition::term).toList());
    assertEquals(found.get(0).to(), found.get(1).from());
  }

  @Test
  void theLongestTermWins() {
    var terms = List.of("Late Amount", "Late Amount Notice", "Fees");
    assertEquals(
        Set.of("Late Amount Notice"),
        Definition.uses(unit("Send a Late Amount Notice without fees."), terms).keySet());
    assertEquals(
        Set.of("Fees"), Definition.uses(unit("The Fees' due date (Fees)."), terms).keySet());
    assertEquals(Set.of(), Definition.uses(unit("It is Late. Amount is open."), terms).keySet());
  }

  @Test
  void assignmentIsAsGoodAsTryingEverything() {
    var random = new Random(7);
    for (int round = 0; round < 300; round++) {
      var value = new double[1 + random.nextInt(5)][];
      int columns = 1 + random.nextInt(5);
      for (int i = 0; i < value.length; i++) {
        value[i] = new double[columns];
        for (int j = 0; j < columns; j++)
          value[i][j] = random.nextInt(3) == 0 ? 0 : random.nextInt(100);
      }
      int[] chosen = Assignment.best(value);
      double sum = 0;
      for (int i = 0; i < value.length; i++) if (chosen[i] >= 0) sum += value[i][chosen[i]];
      assertEquals(best(value, 0, new boolean[columns]), sum, 1e-9);
    }
  }

  private static double best(double[][] value, int row, boolean[] used) {
    if (row == value.length) return 0;
    double best = best(value, row + 1, used);
    for (int j = 0; j < used.length; j++) {
      if (used[j]) continue;
      used[j] = true;
      best = Math.max(best, value[row][j] + best(value, row + 1, used));
      used[j] = false;
    }
    return best;
  }

  @Test
  void differencesPutBothTextsBackTogether() {
    var random = new Random(3);
    for (int round = 0; round < 300; round++) {
      int[] a = random.ints(random.nextInt(9), 0, 4).toArray();
      int[] b = random.ints(random.nextInt(9), 0, 4).toArray();
      int i = 0;
      int j = 0;
      for (var p : WordDiff.compare(a.length, b.length, (x, y) -> a[x] == b[y])) {
        assertEquals(i, p.oldFrom());
        assertEquals(j, p.newFrom());
        i = p.oldTo();
        j = p.newTo();
        if (p.same()) {
          assertArrayEquals(
              java.util.Arrays.copyOfRange(a, p.oldFrom(), i),
              java.util.Arrays.copyOfRange(b, p.newFrom(), j));
        } else {
          assertTrue(p.oldTo() > p.oldFrom() || p.newTo() > p.newFrom());
        }
      }
      assertEquals(a.length, i);
      assertEquals(b.length, j);
    }
  }
}
