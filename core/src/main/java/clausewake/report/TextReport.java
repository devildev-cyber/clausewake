package clausewake.report;

import clausewake.compare.Report;
import clausewake.compare.Report.Certainty;
import clausewake.compare.Report.DiffPart;
import clausewake.compare.Report.Effect;
import clausewake.compare.Report.EffectGroup;
import clausewake.compare.Report.Finding;
import clausewake.compare.Report.Place;
import clausewake.read.Box;
import java.util.List;
import java.util.stream.Collectors;

/** The report as plain text. */
public final class TextReport {
  private static final int EFFECTS_SHOWN = 8;
  private static final int CONTEXT = 5;

  private final Report report;
  private final boolean all;
  private final StringBuilder out = new StringBuilder();

  private TextReport(Report report, boolean all) {
    this.report = report;
    this.all = all;
  }

  /**
   * @param all show every affected clause instead of the most important ones and a count
   */
  public static String render(Report report, boolean all) {
    return new TextReport(report, all).render();
  }

  private void line(String format, Object... values) {
    out.append(String.format(format, values)).append('\n');
  }

  private String render() {
    var s = report.summary();
    if (report.findings().isEmpty()) line("No differences in the wording and no changed effects.");
    else {
      line(
          "%s: %d certain, %d to check. %s affected through definitions: %d certain, %d to check.",
          count(report.findings().size(), "finding"),
          s.certainFindings(),
          s.findingsToCheck(),
          count(s.certainEffects() + s.effectsToCheck(), "other clause"),
          s.certainEffects(),
          s.effectsToCheck());
    }
    line(
        "Unchanged clauses and headings: %d, %d of them with a new number. Correctly updated references: %d.",
        s.unchanged(), s.renumbered(), s.referencesUpdated());
    for (Finding f : report.findings()) finding(f);

    notices("Old version", report.old());
    notices("New version", report.now());
    if (!report.notices().isEmpty()) {
      line("");
      report.notices().forEach(n -> line("Note: %s", n));
    }
    return out.toString();
  }

  private void notices(String name, Report.Document document) {
    if (document.notices().isEmpty() && document.setAside().isEmpty()) return;
    line("");
    line("%s", name);
    document.notices().forEach(n -> line("  %s", n));
    var reasons =
        document.setAside().stream()
            .collect(
                Collectors.groupingBy(
                    a -> a.reason(), java.util.TreeMap::new, Collectors.toList()));
    reasons.forEach(
        (reason, texts) -> {
          line("  Not compared, because it is %s:", reason);
          // Page numbers would make every footer different.
          texts.stream()
              .collect(
                  Collectors.groupingBy(
                      t -> t.text().replaceAll("\\d+", "#"),
                      java.util.LinkedHashMap::new,
                      Collectors.counting()))
              .forEach((text, times) -> line("    \"%s\" %s", text, count(times, "time")));
        });
  }

  private static String count(long n, String name) {
    return n + " " + name + (n == 1 ? "" : "s");
  }

  private void finding(Finding f) {
    line("");
    line(
        "%d. %s%s",
        f.rank(), f.title(), f.certainty() == Certainty.CERTAIN ? "" : "  [please check]");
    line("   %s  %s", where(f), f.detail());
    if (f.reference() != null) {
      var r = f.reference();
      line("   before: %s", r.before() == null ? "(no such clause)" : text(true, r.before()));
      line("   now:    %s", r.after() == null ? "(no such clause)" : text(false, r.after()));
      r.causes().forEach(c -> line("   %s", c));
    } else if (!f.diff().isEmpty()) {
      line("   %s", diff(f.diff()));
    }
    for (EffectGroup g : f.effects()) group(g);
  }

  private void group(EffectGroup g) {
    if (g.count() > 0) {
      line(
          "   Affects %d other clause%s through \"%s\":",
          g.count(), g.count() == 1 ? "" : "s", g.term());
      int room = all ? Integer.MAX_VALUE : EFFECTS_SHOWN;
      int shown = effects(g.direct(), room);
      shown += effects(g.indirect(), room - shown);
      if (shown < g.count()) line("     and %d more (use --all to list them)", g.count() - shown);
    }
    if (!g.changedToo().isEmpty()) {
      line(
          "   \"%s\" is also used in clauses that were changed themselves: %s",
          g.term(), String.join(", ", g.changedToo()));
    }
  }

  private int effects(List<Effect> effects, int room) {
    int shown = 0;
    for (Effect e : effects) {
      if (shown == room) break;
      shown++;
      String path =
          e.path().size() < 2
              ? ""
              : " (through "
                  + e.path().stream()
                      .skip(1)
                      .map(s -> "\"" + s.term() + "\" in " + s.place().label())
                      .collect(Collectors.joining(", then "))
                  + ")";
      line(
          "     %-6s %s%s%s",
          e.label(),
          shorten(report.now().units().get(e.now().unit()).text(), 70),
          path,
          e.certainty() == Certainty.CERTAIN ? "" : "  [please check]");
    }
    return shown;
  }

  private static String where(Finding f) {
    String before = f.old() == null ? null : where(f.old());
    String now = f.now() == null ? null : where(f.now());
    if (before == null) return "[new " + now + "]";
    if (now == null) return "[old " + before + "]";
    return "[old " + before + ", new " + now + "]";
  }

  private static String where(Place place) {
    int page = place.highlights().stream().mapToInt(Box::page).min().orElse(0);
    return place.label() + (page == 0 ? "" : " on page " + page);
  }

  private String text(boolean inOld, Place place) {
    var document = inOld ? report.old() : report.now();
    return document.units().get(place.unit()).text();
  }

  private static String shorten(String text, int length) {
    if (text.length() <= length) return text;
    int cut = text.lastIndexOf(' ', length);
    return text.substring(0, cut < 0 ? length : cut) + " ...";
  }

  /** Changed words with a little context: {@code within [-30-] {+60+} days}. */
  private static String diff(List<DiffPart> parts) {
    var text = new StringBuilder();
    for (int i = 0; i < parts.size(); i++) {
      DiffPart part = parts.get(i);
      if (i > 0) text.append(' ');
      switch (part.change()) {
        case REMOVED -> text.append("[-").append(part.text()).append("-]");
        case ADDED -> text.append("{+").append(part.text()).append("+}");
        case SAME -> text.append(context(part.text(), i > 0, i < parts.size() - 1));
      }
    }
    return text.toString();
  }

  private static String context(String text, boolean before, boolean after) {
    String[] words = text.split(" ");
    int kept = (before ? CONTEXT : 0) + (after ? CONTEXT : 0);
    if (words.length <= kept + 2) return text;
    String start = before ? String.join(" ", List.of(words).subList(0, CONTEXT)) + " " : "";
    String end =
        after
            ? " " + String.join(" ", List.of(words).subList(words.length - CONTEXT, words.length))
            : "";
    return start + "..." + end;
  }
}
