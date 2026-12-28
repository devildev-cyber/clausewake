// Feasibility probe: compare two PDFs of a contract and report effects, not only edits.
//
// It writes two made-up contracts as PDFs with known edits, forgets the text, reads the PDFs back, and
// must find the edits and what they do to clauses whose own wording did not change.
import java.io.File;
import java.util.*;
import java.util.regex.*;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.*;
import org.apache.pdfbox.text.*;

public class Probe {
  static final String[] AGREED = {
    "1.1 \"Fees\" means the amounts listed in Schedule A.",
    "1.2 \"Services\" means the design work described in Schedule B.",
    "1.3 \"Late Amount\" means any Fees not paid within 30 days of an invoice.",
    "2.1 The Supplier will provide the Services with reasonable care and skill, using suitable staff.",
    "2.2 The Client may request changes to the Services in writing, and the Supplier will answer within 5 days.",
    "3.1 The Client will pay the Fees within 30 days of the date of each invoice sent by the Supplier.",
    "3.2 Interest of 1 percent per month applies to each Late Amount until it is paid in full.",
    "4.1 Either party may end this agreement by giving the other party 30 days of written notice.",
    "4.2 If the Client ends this agreement early, clause 5.1 still applies.",
    "5.1 The Client will pay for all work that was completed before the end date of this agreement.",
    "5.2 The liability of the Supplier is limited to the Fees paid during the previous 12 months.",
    "5.3 The limit in clause 5.2 does not apply to deliberate misconduct by either party.",
    "6.1 Each party will keep the business information of the other party confidential."};
  static final String[] FINAL = {
    "1.1 \"Fees\" means the amounts listed in Schedule A, less any discount chosen by the Client.",
    AGREED[1], AGREED[2], AGREED[3], AGREED[5], AGREED[6], AGREED[7], AGREED[8],
    "5.1 The Supplier will return all documents and materials to the Client within 5 days.",
    AGREED[9].replace("5.1", "5.2"), AGREED[10].replace("5.2 The", "5.3 The"),
    AGREED[11].replace("5.3 The", "5.4 The"), AGREED[12], AGREED[4].replace("2.2 ", "6.2 ")};

  record Line(int page, float y, String text) {}
  record Clause(String number, String text) {}

  static void write(String[] clauses, float width, File out) throws Exception {
    try (var doc = new PDDocument()) {
      var font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
      float size = 11, top = 300, y = 0;
      PDPageContentStream page = null;
      for (String clause : clauses) {
        var lines = new ArrayList<String>();
        var line = new StringBuilder();
        for (String word : clause.split(" ")) {
          if (font.getStringWidth(line + " " + word) / 1000 * size > width) { lines.add(line.toString()); line.setLength(0); }
          line.append(line.isEmpty() ? "" : " ").append(word);
        }
        lines.add(line.toString());
        for (String text : lines) {
          if (page == null || y < 60) {
            if (page != null) page.close();
            var sheet = new PDPage(new PDRectangle(width + 100, 360));
            doc.addPage(sheet);
            page = new PDPageContentStream(doc, sheet);
            show(page, font, 8, 50, 335, "Design Services Agreement");
            show(page, font, 8, 50, 25, "Page " + doc.getNumberOfPages());
            y = top;
          }
          show(page, font, size, 50, y, text);
          y -= 15;
        }
        y -= 8;
      }
      page.close();
      doc.save(out);
    }
  }
  static void show(PDPageContentStream p, PDFont f, float s, float x, float y, String t) throws Exception {
    p.beginText(); p.setFont(f, s); p.newLineAtOffset(x, y); p.showText(t); p.endText();
  }

  static List<Clause> read(File file) throws Exception {
    var lines = new ArrayList<Line>();
    int pages;
    try (var doc = Loader.loadPDF(file)) {
      pages = doc.getNumberOfPages();
      new PDFTextStripper() {
        @Override protected void writeString(String text, List<TextPosition> at) {
          lines.add(new Line(getCurrentPageNo(), at.get(0).getYDirAdj(), text.strip()));
        }
      }.getText(doc);
    }
    // Text at the same height on every page, ignoring digits, is a header or footer.
    var seen = new HashMap<String, Set<Integer>>();
    for (Line l : lines) seen.computeIfAbsent(key(l), k -> new HashSet<>()).add(l.page);
    var clauses = new ArrayList<Clause>();
    var start = Pattern.compile("^(\\d+\\.\\d+) (.*)");
    for (Line l : lines) {
      if (pages > 1 && seen.get(key(l)).size() == pages) continue;
      Matcher m = start.matcher(l.text);
      if (m.matches()) clauses.add(new Clause(m.group(1), m.group(2)));
      else if (!clauses.isEmpty()) { Clause c = clauses.removeLast(); clauses.add(new Clause(c.number, c.text + " " + l.text)); }
    }
    return clauses;
  }
  static String key(Line l) { return Math.round(l.y) + l.text.replaceAll("\\d+", "#"); }

  static double alike(String a, String b) {
    var x = new ArrayList<>(List.of(a.toLowerCase().split("\\W+")));
    var y = List.of(b.toLowerCase().split("\\W+"));
    int total = x.size() + y.size(), shared = 0;
    for (String w : y) if (x.remove(w)) shared++;
    return 2.0 * shared / total;
  }

  public static void main(String[] args) throws Exception {
    File a = new File("agreed.pdf"), b = new File("final.pdf");
    write(AGREED, 330, a);
    write(FINAL, 290, b);   // a different page width, so every line breaks somewhere else
    List<Clause> old = read(a), now = read(b);
    System.out.printf("read %d and %d clauses%n", old.size(), now.size());

    // Pair clauses by wording, best match first. Numbers are not used.
    record Pair(int i, int j, double score) {}
    var pairs = new ArrayList<Pair>();
    for (int i = 0; i < old.size(); i++) for (int j = 0; j < now.size(); j++)
      pairs.add(new Pair(i, j, alike(old.get(i).text, now.get(j).text)));
    pairs.sort(Comparator.comparingDouble(p -> -p.score));
    var to = new TreeMap<Integer, Integer>();
    for (Pair p : pairs) if (p.score > 0.6 && !to.containsKey(p.i) && !to.containsValue(p.j)) to.put(p.i, p.j);

    System.out.println("\nEdits");
    var changedTerms = new LinkedHashSet<String>();
    var means = Pattern.compile("^\"([^\"]+)\" means");
    var edited = new HashSet<Integer>();
    to.forEach((i, j) -> {
      Clause o = old.get(i), n = now.get(j);
      if (!o.text.equals(n.text)) {
        edited.add(j);
        System.out.printf("  %s reworded: %s%n", n.number, n.text);
        Matcher m = means.matcher(n.text);
        if (m.find()) changedTerms.add(m.group(1));
      }
      if (!o.number.equals(n.number)) System.out.printf("  %s is now %s, same words: %b%n", o.number, n.number, o.text.equals(n.text));
    });
    for (int j = 0; j < now.size(); j++) if (!to.containsValue(j)) System.out.printf("  %s is new: %s%n", now.get(j).number, now.get(j).text);
    for (int i = 0; i < old.size(); i++) if (!to.containsKey(i)) System.out.printf("  %s was removed%n", old.get(i).number);

    System.out.println("\nEffects on clauses whose own words did not change");
    var queue = new ArrayDeque<>(changedTerms);
    var via = new HashMap<String, String>();
    changedTerms.forEach(t -> via.put(t, t));
    while (!queue.isEmpty()) {
      String term = queue.poll();
      for (int j = 0; j < now.size(); j++) {
        Clause c = now.get(j);
        if (edited.contains(j) || !Pattern.compile("\\b" + Pattern.quote(term) + "\\b").matcher(c.text).find()) continue;
        Matcher m = means.matcher(c.text);
        boolean defines = m.find();
        if (defines && m.group(1).equals(term)) continue;
        System.out.printf("  %s uses %s%n", c.number, via.get(term));
        if (defines && !via.containsKey(m.group(1))) { via.put(m.group(1), m.group(1) + ", which depends on " + via.get(term)); queue.add(m.group(1)); }
      }
    }
    var ref = Pattern.compile("clause (\\d+\\.\\d+)");
    to.forEach((i, j) -> {
      Matcher x = ref.matcher(old.get(i).text), y = ref.matcher(now.get(j).text);
      while (x.find() && y.find()) {
        int before = find(old, x.group(1)), after = find(now, y.group(1));
        if (before >= 0 && !Objects.equals(to.get(before), after < 0 ? null : after))
          System.out.printf("  %s still says \"clause %s\", but that is a different clause now%n      before: %s%n      now:    %s%n",
            now.get(j).number, y.group(1), old.get(before).text, after < 0 ? "(missing)" : now.get(after).text);
      }
    });
  }
  static int find(List<Clause> list, String number) {
    for (int i = 0; i < list.size(); i++) if (list.get(i).number.equals(number)) return i;
    return -1;
  }
}
