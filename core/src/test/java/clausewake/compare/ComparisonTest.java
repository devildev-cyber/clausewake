package clausewake.compare;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import clausewake.compare.Report.Certainty;
import clausewake.compare.Report.Effect;
import clausewake.compare.Report.Finding;
import clausewake.compare.Report.Kind;
import clausewake.read.Contract;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class ComparisonTest {
  private static final String[] AGREED = {
    "1 Definitions",
    "1.1 \"Fees\" means the amounts listed in Schedule A.",
    "1.2 \"Late Amount\" means any Fees not paid within 30 days of an invoice.",
    "2 Payment",
    "2.1 The Client will pay the Fees within 30 days of each invoice.",
    "2.2 Interest of 1 percent per month applies to each Late Amount.",
    "3 End",
    "3.1 Either party may end this agreement by giving written notice.",
    "3.2 If the Client ends this agreement early, clause 4.1 still applies.",
    "4 After the end",
    "4.1 The Client will pay for all work completed before the end date.",
    "4.2 The rule in clause 4.1 also covers work by subcontractors.",
  };

  private static String[] with(int at, String text) {
    String[] copy = AGREED.clone();
    copy[at] = text;
    return copy;
  }

  private static Report compare(String[] old, String... now) {
    return Comparison.compare(Texts.contract(old), Texts.contract(now));
  }

  /** Short form: kind, old label, new label. */
  private static List<String> kinds(Report report) {
    return report.findings().stream()
        .map(
            f ->
                f.kind()
                    + " "
                    + (f.old() == null ? "-" : f.old().label())
                    + " "
                    + (f.now() == null ? "-" : f.now().label()))
        .toList();
  }

  private static Finding only(Report report, Kind kind) {
    var found = report.findings().stream().filter(f -> f.kind() == kind).toList();
    assertEquals(1, found.size(), kinds(report).toString());
    return found.getFirst();
  }

  private static String[] insertedBeforePayment(String second) {
    return new String[] {
      AGREED[0],
      AGREED[1],
      AGREED[2],
      AGREED[3],
      AGREED[4],
      AGREED[5],
      AGREED[6],
      AGREED[7],
      AGREED[8],
      AGREED[9],
      "4.1 The Supplier returns all documents within 5 days.",
      "4.2 The Client will pay for all work completed before the end date.",
      second
    };
  }

  @Test
  void theSameContractHasNoFindings() {
    Report report = compare(AGREED, AGREED);
    assertTrue(report.findings().isEmpty(), kinds(report).toString());
    assertEquals(AGREED.length, report.summary().unchanged());
  }

  @Test
  void aReferenceThatWasNotUpdatedNamesAnotherClause() {
    Report report =
        compare(
            AGREED,
            insertedBeforePayment(
                "4.3 The rule in clause 4.2 also covers work by subcontractors."));
    assertEquals(List.of("REFERENCE 3.2 3.2", "ADDED - 4.1"), kinds(report));
    Finding f = only(report, Kind.REFERENCE);
    assertEquals("clause 4.1", f.reference().shown());
    assertEquals("4.1", f.reference().before().label());
    assertEquals("4.1", f.reference().after().label());
    assertEquals("4.2", f.reference().movedTo());
    assertEquals(List.of("The new 4.1 was inserted before it."), f.reference().causes());
    assertEquals(Certainty.CERTAIN, f.certainty());
    // The other reference was updated together with the number of its clause. It is only counted.
    assertEquals(1, report.summary().referencesUpdated());
    assertEquals(2, report.summary().renumbered());
  }

  @Test
  void aReferenceToARemovedClauseNamesNothing() {
    Report report =
        compare(
            AGREED,
            AGREED[0],
            AGREED[1],
            AGREED[2],
            AGREED[3],
            AGREED[4],
            AGREED[5],
            AGREED[6],
            AGREED[7],
            AGREED[8],
            "4 After the end",
            "4.2 Work by subcontractors is not covered by this agreement.");
    Finding f =
        report.findings().stream()
            .filter(x -> x.kind() == Kind.REFERENCE)
            .findFirst()
            .orElseThrow();
    assertEquals(null, f.reference().after());
    assertTrue(f.title().contains("no such clause"), f.title());
  }

  @Test
  void aReferencePointedElsewhereOnPurposeIsAnEdit() {
    Report report =
        compare(
            AGREED,
            with(8, "3.2 If the Client ends this agreement early, clause 4.2 still applies."));
    assertEquals(List.of("REWORDED 3.2 3.2"), kinds(report));
  }

  @Test
  void effectsFollowDefinitionsAndAreGroupedUnderTheirCause() {
    Report report =
        compare(
            AGREED,
            with(1, "1.1 \"Fees\" means the amounts listed in Schedule A, less any discount."));
    Finding f = only(report, Kind.REWORDED);
    assertEquals(1, report.findings().size());
    var group = f.effects().getFirst();
    assertEquals("Fees", group.term());
    assertEquals(
        Set.of("1.2", "2.1"),
        group.direct().stream().map(Effect::label).collect(Collectors.toSet()));
    assertEquals(List.of("2.2"), group.indirect().stream().map(Effect::label).toList());
    assertEquals(
        List.of("Fees", "Late Amount"),
        group.indirect().getFirst().path().stream().map(Report.PathStep::term).toList());
    assertEquals(3, report.summary().certainEffects());
  }

  @Test
  void anEditedClauseThatUsesTheTermIsNamedButNotCountedAsAnEffect() {
    String[] now = with(1, "1.1 \"Fees\" means the amounts listed in Schedule B.");
    now[4] = "2.1 The Client will pay the Fees within 60 days of each invoice.";
    Report report = compare(AGREED, now);
    var group =
        report.findings().stream().flatMap(f -> f.effects().stream()).findFirst().orElseThrow();
    assertEquals(List.of("2.1"), group.changedToo());
    assertEquals(List.of("1.2"), group.direct().stream().map(Effect::label).toList());
  }

  @Test
  void aRemovedDefinitionAffectsTheClausesThatStillUseIt() {
    String[] old = {
      "1.1 \"Fees\" means the amounts listed in Schedule A.",
      "1.2 The Client pays the Fees monthly."
    };
    Report report = compare(old, "1.1 The Client pays the Fees monthly.");
    var group = only(report, Kind.REMOVED).effects().getFirst();
    assertEquals("removed", group.change());
    assertEquals(List.of("1.1"), group.direct().stream().map(Effect::label).toList());
    assertTrue(group.direct().getFirst().path().getFirst().inOld());
  }

  @Test
  void whatCannotBeFollowedIsSaid() {
    String[] both = {
      "1.1 \"Fees\" means the amounts listed in Schedule A.",
      "1.2 \"Fees\" means the amounts agreed by email.",
      "1.3 The Client pays the Fees as described in clause 9.9."
    };
    Report report = compare(both, both);
    assertEquals(List.of(), report.findings());
    assertEquals(
        List.of(
            "1.3 refers to clause 9.9, but neither version has such a clause.",
            "\"Fees\" is defined more than once in the old version. Only the first definition was followed.",
            "\"Fees\" is defined more than once in the new version. Only the first definition was followed."),
        report.notices());
  }

  @Test
  void aFindingIsNotMoreCertainThanThePairItDependsOn() {
    String[] old = {
      "2 Services",
      "2.1 Before work starts, the Supplier will send a project plan with dates for each delivery.",
      "2.2 The Client will give the Supplier access to its premises when this is needed.",
      "2.3 If a delivery is late, the Supplier will say why and give a new date within 10 days.",
      "2.4 All deliveries must follow the brand guidelines that the Client supplied.",
      "2.5 Software and equipment needed for the work are provided at its own cost."
    };
    String[] now = {
      "2 Services",
      "2.1 A schedule showing every delivery date must reach the Client before any work begins.",
      old[2],
      old[3],
      "2.4 Before each delivery, the Supplier will send the Client drawings for approval.",
      "2.5" + old[4].substring(3),
      "2.6" + old[5].substring(3)
    };
    Report report = compare(old, now);
    // The old 2.1 resembles the new 2.4, but the new 2.1 stands in its place.
    assertEquals(
        Set.of("REWORDED 2.1 2.4", "MOVED 2.1 2.4", "ADDED - 2.1"), Set.copyOf(kinds(report)));
    assertEquals(Certainty.PLEASE_CHECK, only(report, Kind.REWORDED).certainty());
    assertEquals(Certainty.PLEASE_CHECK, only(report, Kind.ADDED).certainty());
    assertEquals("2.1", only(report, Kind.ADDED).counterpart().label());
  }

  @Test
  void circlesAreFollowedOnceAndReported() {
    String[] old = {
      "1.1 \"Alpha\" means a thing used with Beta.",
      "1.2 \"Beta\" means a thing used with Gamma.",
      "1.3 \"Gamma\" means a thing used with Alpha.",
      "1.4 Every Gamma is painted blue."
    };
    String[] now = old.clone();
    now[0] = "1.1 \"Alpha\" means an object used with Beta.";
    Report report = compare(old, now);
    assertEquals(3, only(report, Kind.REWORDED).effects().getFirst().count());
    assertEquals(
        List.of("These definitions depend on each other in a circle: Alpha, Beta, Gamma."),
        report.notices());
  }

  @Test
  void aClauseThatMovedToAnotherSectionIsReportedOnce() {
    Report report =
        compare(
            AGREED,
            AGREED[0],
            AGREED[1],
            AGREED[2],
            AGREED[3],
            AGREED[4],
            AGREED[6].replace("3", "3"),
            AGREED[7],
            AGREED[8],
            "3.3 Interest of 1 percent per month applies to each Late Amount.",
            AGREED[9],
            AGREED[10],
            AGREED[11]);
    assertEquals(List.of("MOVED 2.2 3.3"), kinds(report));
  }

  @Test
  void aWholeSectionThatMovedIsOneFinding() {
    String[] old = {
      "1 Fruit",
      "1.1 Apples are red.",
      "1.2 Pears are green.",
      "2 Tools",
      "2.1 Hammers are heavy.",
      "3 Animals",
      "3.1 Cats sleep a lot.",
      "3.2 Dogs like long walks."
    };
    String[] now = {
      "1 Tools",
      "1.1 Hammers are heavy.",
      "2 Animals",
      "2.1 Cats sleep a lot.",
      "2.2 Dogs like long walks.",
      "3 Fruit",
      "3.1 Apples are red.",
      "3.2 Pears are green."
    };
    assertEquals(List.of("MOVED 1 3"), kinds(compare(old, now)));
  }

  /** Share of words in common, the measure that a fixed limit would use. */
  private static double sharedWords(String a, String b) {
    var x = new java.util.ArrayList<>(List.of(a.toLowerCase().split("\\W+")));
    var y = List.of(b.toLowerCase().split("\\W+"));
    int total = x.size() + y.size();
    int shared = 0;
    for (String w : y) if (x.remove(w)) shared++;
    return 2.0 * shared / total;
  }

  /**
   * One fixed limit on shared words fails in both directions. Here two different clauses share more
   * words than two versions of the same clause.
   */
  @Test
  void noFixedLimitSeparatesRewordedFromNew() {
    String hire = "The Supplier will not hire employees of the Client during the project.";
    String replaced = "The Supplier will not show drawings of the Client during the project.";
    String cover = "Insurance for the vans must be in place before any delivery starts.";
    String coverNow =
        "Before the first delivery the Supplier arranges insurance that includes its vans.";
    assertTrue(sharedWords(hire, replaced) > 0.6);
    assertTrue(sharedWords(cover, coverNow) < 0.6);

    String[] old = {
      "1 Rules", "1.1 Visitors sign the guest book.", "1.2 " + hire, "1.3 Lunch is at noon.",
      "2 Transport", "2.1 Vans are parked behind the building.", "2.2 " + cover,
          "2.3 Drivers carry a phone."
    };
    String[] now = {
      "1 Rules",
      "1.1 Visitors sign the guest book.",
      "1.2 " + hire,
      "1.3 Lunch is at noon.",
      "2 Transport",
      "2.1 Vans are parked behind the building.",
      "2.2 " + coverNow,
      "2.3 Drivers carry a phone.",
      "2.4 " + replaced
    };
    Report report = compare(old, now);
    // The similar clause elsewhere is new, and the rewritten one is recognised but marked.
    assertEquals(Set.of("REWORDED 2.2 2.2", "ADDED - 2.4"), Set.copyOf(kinds(report)));
    assertEquals(Certainty.PLEASE_CHECK, only(report, Kind.REWORDED).certainty());
  }

  @Test
  void aClauseReplacedByUnrelatedWordsIsShownFromBothSides() {
    Report report =
        compare(
            AGREED,
            with(7, "3.1 The contract runs for a fixed period of two years without exception."));
    Finding removed = only(report, Kind.REMOVED);
    Finding added = only(report, Kind.ADDED);
    assertEquals(Certainty.PLEASE_CHECK, removed.certainty());
    assertEquals("3.1", removed.counterpart().label());
    assertEquals("3.1", added.counterpart().label());
  }

  @Test
  void aReferenceToAReplacedClauseAsksForACheck() {
    Report report =
        compare(AGREED, with(10, "4.1 No further money is owed once the agreement stops."));
    var names = report.findings().stream().filter(f -> f.kind() == Kind.REFERENCE).toList();
    assertEquals(2, names.size());
    for (Finding f : names) {
      assertEquals(Certainty.PLEASE_CHECK, f.certainty());
      assertTrue(f.title().endsWith("which was rewritten or replaced"), f.title());
    }
  }

  @Test
  void typographyAndLineBreaksAreNotChanges() {
    Contract old = Texts.contract("1.1 The \"final\" report isn't a third-party file.");
    Contract now =
        Texts.contract(
            "1.1 The \u201c\uFB01nal\u201d report isn\u2019t a third\u2010party \uFB01le.");
    assertTrue(Comparison.compare(old, now).findings().isEmpty());
  }

  @Test
  void moneyAndTimeRankAboveOrdinaryWords() {
    String[] now = with(7, "3.1 Either party may finish this agreement by giving written notice.");
    now[4] = "2.1 The Client will pay the Fees within 90 days of each invoice.";
    Report report = compare(AGREED, now);
    assertEquals(List.of("REWORDED 2.1 2.1", "REWORDED 3.1 3.1"), kinds(report));
    assertFalse(report.findings().getFirst().reasons().isEmpty());
  }
}
