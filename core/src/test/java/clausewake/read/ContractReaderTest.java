package clausewake.read;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ContractReaderTest {

  private static List<String> labels(Contract contract) {
    return contract.units().stream().map(Unit::label).toList();
  }

  private static Unit unit(Contract contract, String label) {
    return contract.units().stream().filter(u -> u.label().equals(label)).findFirst().orElseThrow();
  }

  @Test
  void readsClausesHeadingsAndTheTextAroundThem() throws Exception {
    try (var pdf = new Pdfs()) {
      Contract c =
          pdf.page()
              .paragraph("This agreement is made between two companies.")
              .paragraph("1. Payment")
              .paragraph("1.1 The Client will pay each invoice", "within thirty days.")
              .paragraph("1.2 Prices are fixed.")
              .paragraph("2. Law")
              .paragraph("2.1 The law of the seller applies.")
              .paragraph("Schedule A")
              .paragraph("Design: 400 euros.")
              .paragraph("Signed for both companies.")
              .read();
      assertEquals(
          List.of("opening text", "1", "1.1", "1.2", "2", "2.1", "Schedule A", "signature block"),
          labels(c));
      assertEquals(Unit.Kind.HEADING, unit(c, "1").kind());
      assertEquals("The Client will pay each invoice within thirty days.", unit(c, "1.1").text());
      assertEquals(unit(c, "1").index(), unit(c, "1.1").parent());
      assertEquals("Schedule A Design: 400 euros.", unit(c, "Schedule A").text());
      assertTrue(c.notices().isEmpty(), c.notices().toString());
    }
  }

  @Test
  void aNumberAtTheStartOfALineIsNotAlwaysAClause() throws Exception {
    try (var pdf = new Pdfs()) {
      Contract c =
          pdf.page()
              .paragraph(
                  "1.1 If the work stops early, the rules in clause", "1.2 apply to all of it.")
              .paragraph(
                  "1.2 The buyer pays within", "2 weeks and gets a receipt within", "30 days.")
              .paragraph("1.3 This is described in clauses 1.1 and", "1.4 below.")
              .paragraph("1.4 The end.")
              .read();
      assertEquals(List.of("1.1", "1.2", "1.3", "1.4"), labels(c));
      assertEquals(
          "The buyer pays within 2 weeks and gets a receipt within 30 days.",
          unit(c, "1.2").text());
    }
  }

  @Test
  void wideTypeAndWideLinesDoNotTurnAWrappedNumberIntoAClause() throws Exception {
    try (var pdf = new Pdfs()) {
      Contract c =
          pdf.page()
              .type(Standard14Fonts.FontName.COURIER, 9.5f, 13.8f)
              .paragraph("1 Changes")
              .paragraph(
                  "1.1 The seller answers each request within", "2 days, as described above.")
              .paragraph("2 Law")
              .paragraph("2.1 The law of the seller applies to all of", "this agreement.")
              .read();
      assertEquals(List.of("1", "1.1", "2", "2.1"), labels(c));
      assertEquals("Law", unit(c, "2").text());
    }
  }

  @Test
  void numberingThatSkipsAClauseIsReadAndReported() throws Exception {
    try (var pdf = new Pdfs()) {
      pdf.page();
      String[][] clauses = {
        {"1.1", "The first clause has two lines, so that", "the distance between lines is known."},
        {"1.2", "The second clause also has two lines, so that", "the distance is regular."},
        {"1.5", "The third clause follows a gap in the numbering."}
      };
      float y = 760;
      for (String[] clause : clauses) {
        pdf.text(60, y, clause[0]);
        for (int i = 1; i < clause.length; i++, y -= 14) pdf.text(100, y, clause[i]);
        y -= 9;
      }
      Contract c = pdf.read();
      assertEquals(List.of("1.1", "1.2", "1.5"), labels(c));
      assertEquals(List.of("The numbering jumps from 1.2 to 1.5."), c.notices());
    }
  }

  @Test
  void headersAndFootersAreSetAsideButNotLost() throws Exception {
    try (var pdf = new Pdfs()) {
      for (int p = 1; p <= 3; p++) {
        pdf.page()
            .text(60, 800, "Draft for discussion")
            .text(280, 30, "Page " + p)
            .paragraph(
                "1." + p + " Clause text that is different on page " + "abc".charAt(p - 1) + ".");
      }
      Contract c = pdf.read();
      assertEquals(List.of("1.1", "1.2", "1.3"), labels(c));
      assertEquals(6, c.setAside().size());
      assertEquals("Clause text that is different on page b.", unit(c, "1.2").text());
    }
  }

  @Test
  void aClauseCanContinueOnTheNextPage() throws Exception {
    try (var pdf = new Pdfs()) {
      Contract c =
          pdf.page()
              .paragraph("1.1 This clause starts on one page and")
              .page()
              .paragraph("ends on the next.")
              .paragraph("1.2 Next clause.")
              .read();
      assertEquals("This clause starts on one page and ends on the next.", unit(c, "1.1").text());
      assertEquals(2, unit(c, "1.1").words().getLast().boxes().getFirst().page());
    }
  }

  @Test
  void wordsSplitAtTheEndOfALineAreClosed() throws Exception {
    try (var pdf = new Pdfs()) {
      Contract c =
          pdf.page()
              .paragraph("1.1 The agree-", "ment covers third-", "party work.")
              .paragraph("1.2 A third-party report is needed.")
              .read();
      Unit unit = unit(c, "1.1");
      assertEquals("The agreement covers third-party work.", unit.text());
      assertEquals(2, unit.words().get(1).boxes().size());
      assertTrue(unit.words().get(1).joined());
    }
  }

  @Test
  void wordBoxesLieWhereTheWordIsPrinted() throws Exception {
    try (var pdf = new Pdfs()) {
      Contract c = pdf.page().text(60, 700, "1.1 Money").read();
      Box box = unit(c, "1.1").words().getFirst().boxes().getFirst();
      // "1.1 " is 18.3 points wide in 11 point Helvetica, and the page is 841.9 points high.
      assertEquals(78.3, box.x(), 0.2);
      assertEquals(841.9 - 700, box.y() + 0.8 * 11, 0.2);
    }
  }

  @Test
  void aTitleIsNotPartOfTheOpeningText() throws Exception {
    try (var pdf = new Pdfs()) {
      Contract c =
          pdf.page()
              .text(60, 800, 18, 0, "Design Services Agreement")
              .paragraph("This agreement is made between two companies.")
              .paragraph("1.1 First.")
              .read();
      assertEquals(List.of("title", "opening text", "1.1"), labels(c));
    }
  }

  @Test
  void sidewaysTextIsSetAside() throws Exception {
    try (var pdf = new Pdfs()) {
      Contract c =
          pdf.page().paragraph("1.1 The clause text.").text(30, 300, 11, 90, "CONFIDENTIAL").read();
      assertEquals("The clause text.", unit(c, "1.1").text());
      assertEquals("CONFIDENTIAL", c.setAside().getFirst().text());
    }
  }

  @Test
  void columnsAreReported() throws Exception {
    try (var pdf = new Pdfs()) {
      pdf.page();
      for (int i = 0; i < 8; i++) {
        pdf.text(60, 700 - 14 * i, "Text on the left").text(320, 700 - 14 * i, "text on the right");
      }
      assertTrue(pdf.read().notices().getFirst().contains("columns"));
    }
  }

  @Test
  void aScanIsRefusedAndASingleScannedPageIsReported() throws Exception {
    try (var pdf = new Pdfs()) {
      pdf.page().page();
      var e = assertThrows(UnreadableContract.class, pdf::read);
      assertTrue(e.getMessage().contains("scan"));
    }
    try (var pdf = new Pdfs()) {
      Contract c = pdf.page().paragraph("1.1 Text.").page().read();
      assertTrue(c.notices().getFirst().contains("page 2"), c.notices().toString());
    }
  }

  @Test
  void protectedAndDamagedFilesAreRefusedWithAnExplanation(@TempDir Path folder) throws Exception {
    Path locked = folder.resolve("locked.pdf");
    try (var pdf = new Pdfs()) {
      pdf.page().paragraph("1.1 Text.").read();
      pdf.document.protect(new StandardProtectionPolicy("owner", "user", new AccessPermission()));
      pdf.document.save(locked.toFile());
    }
    var e = assertThrows(UnreadableContract.class, () -> ContractReader.read(locked));
    assertTrue(e.getMessage().contains("password"));

    Path damaged = Files.writeString(folder.resolve("damaged.pdf"), "this is not a PDF");
    assertThrows(UnreadableContract.class, () -> ContractReader.read(damaged));
    assertThrows(UnreadableContract.class, () -> ContractReader.read(folder.resolve("none.pdf")));
  }

  @Test
  void ordinaryNumberingIsRecognised() {
    for (String[] step :
        new String[][] {
          {"", "1"},
          {"", "1.1"},
          {"1", "1.1"},
          {"1.9", "1.10"},
          {"1.2", "2"},
          {"1.2", "2.1"},
          {"2.3.4", "2.4"},
          {"2.3", "2.3.1"}
        }) assertTrue(ClauseBuilder.follows(step[0], step[1]), step[0] + " to " + step[1]);
    for (String[] step :
        new String[][] {{"1", "30"}, {"4.2", "4.4"}, {"5.1", "4.1"}, {"1.1", "1.1"}}) {
      assertTrue(!ClauseBuilder.follows(step[0], step[1]), step[0] + " to " + step[1]);
    }
  }
}
