package clausewake.app;

import clausewake.compare.Comparison;
import clausewake.compare.Report;
import clausewake.read.Contract;
import clausewake.read.ContractReader;
import clausewake.read.Unit;
import clausewake.read.UnreadableContract;
import clausewake.report.TextReport;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/** The command line. */
public final class Main {
  public static final String VERSION = "0.1.0";

  private static final String USAGE =
      """
      clausewake %s: what the changes in a contract do

        clausewake compare OLD.pdf NEW.pdf [--all] [--json FILE]
            Print the findings. --all lists every affected clause.
            --json also writes the full result to FILE, or to standard output for "-".
        clausewake read FILE.pdf
            Print the clauses as they were read, to check that a file is understood.
        clausewake serve [OLD.pdf NEW.pdf] [--port N]
            Start the viewer on this computer and print its address.

      Exit status: 0 no findings, 1 findings, 2 the comparison could not be made.
      """
          .formatted(VERSION);

  /** Kept in a field, because a logger that nobody holds loses its level. */
  private static final Logger PDFBOX_LOG = Logger.getLogger("org.apache.pdfbox");

  private Main() {}

  public static void main(String[] args) {
    System.setProperty("java.awt.headless", "true");
    keepFontCacheOutOfHome();
    PDFBOX_LOG.setLevel(Level.SEVERE);
    var out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
    var err = new PrintStream(System.err, true, StandardCharsets.UTF_8);
    int status = run(List.of(args), out, err);
    // The server keeps running in the background.
    if (status >= 0) System.exit(status);
  }

  /** PDFBox writes a list of the installed fonts to the home folder unless it is told otherwise. */
  private static void keepFontCacheOutOfHome() {
    if (System.getProperty("pdfbox.fontcache") != null) return;
    String base = System.getenv("XDG_CACHE_HOME");
    Path folder =
        (base == null || base.isBlank()
                ? Path.of(System.getProperty("user.home"), ".cache")
                : Path.of(base))
            .resolve("clausewake");
    try {
      Files.createDirectories(folder);
      System.setProperty("pdfbox.fontcache", folder.toString());
    } catch (IOException e) {
      System.err.println("The font cache cannot be stored in " + folder + ": " + e.getMessage());
    }
  }

  static int run(List<String> args, PrintStream out, PrintStream err) {
    try {
      if (args.isEmpty() || args.contains("--help") || args.contains("-h")) {
        out.print(USAGE);
        return args.isEmpty() ? 2 : 0;
      }
      if (args.getFirst().equals("--version")) {
        out.println(VERSION);
        return 0;
      }
      var rest = new ArrayList<>(args.subList(1, args.size()));
      return switch (args.getFirst()) {
        case "compare" -> compare(rest, out);
        case "read" -> read(rest, out);
        case "serve" -> serve(rest, out);
        default -> throw new Wrong("There is no command \"" + args.getFirst() + "\".");
      };
    } catch (Wrong e) {
      err.println(e.getMessage());
      err.println("Run \"clausewake --help\" for the commands.");
    } catch (UnreadableContract e) {
      err.println(e.getMessage());
    } catch (IOException | UncheckedIOException e) {
      err.println("Reading or writing failed: " + e.getMessage());
    } catch (RuntimeException e) {
      // Without this, Java would exit with status 1, which means "there are findings".
      err.println("Clausewake failed because of a mistake in the program:");
      e.printStackTrace(err);
    }
    return 2;
  }

  /** The command was used wrongly. */
  private static final class Wrong extends RuntimeException {
    private static final long serialVersionUID = 1L;

    Wrong(String message) {
      super(message);
    }
  }

  private static String option(List<String> args, String name) {
    int at = args.indexOf(name);
    if (at < 0) return null;
    if (at + 1 >= args.size()) throw new Wrong(name + " needs a value.");
    args.remove(at);
    return args.remove(at);
  }

  private static void files(List<String> args, int... allowed) {
    for (String a : args)
      if (a.startsWith("--")) throw new Wrong("There is no option " + a + " here.");
    for (int n : allowed) if (args.size() == n) return;
    throw new Wrong(
        "Expected " + allowed[allowed.length - 1] + " PDF file(s), but got " + args.size() + ".");
  }

  private static int compare(List<String> args, PrintStream out)
      throws IOException, UnreadableContract {
    String json = option(args, "--json");
    boolean all = args.remove("--all");
    files(args, 2);
    Path old = Path.of(args.get(0));
    Path now = Path.of(args.get(1));
    Report report = Comparison.compare(ContractReader.read(old), ContractReader.read(now));
    if (json != null) {
      byte[] bytes =
          Json.bytes(report, String.valueOf(old.getFileName()), String.valueOf(now.getFileName()));
      if (json.equals("-")) out.write(bytes, 0, bytes.length);
      else Files.write(Path.of(json), bytes);
    }
    if (!"-".equals(json)) out.print(TextReport.render(report, all));
    out.flush();
    return report.findings().isEmpty() ? 0 : 1;
  }

  private static int read(List<String> args, PrintStream out)
      throws IOException, UnreadableContract {
    files(args, 1);
    Contract contract = ContractReader.read(Path.of(args.getFirst()));
    for (Unit u : contract.units()) {
      out.printf("%-8s %-13s %s%n", u.kind().toString().toLowerCase(), u.label(), u.text());
    }
    contract
        .setAside()
        .forEach(s -> out.printf("%nPage %d, %s: %s", s.page(), s.reason(), s.text()));
    if (!contract.setAside().isEmpty()) out.println();
    contract.notices().forEach(n -> out.println("Note: " + n));
    return 0;
  }

  /** Returns -1, because the program keeps running until it is stopped. */
  private static int serve(List<String> args, PrintStream out)
      throws IOException, UnreadableContract {
    String port = option(args, "--port");
    files(args, 0, 2);
    var viewer = new Viewer(port == null ? 0 : portNumber(port));
    boolean ready = false;
    try {
      if (args.size() == 2) viewer.show(Path.of(args.get(0)), Path.of(args.get(1)));
      viewer.start();
      ready = true;
    } finally {
      if (!ready) viewer.close();
    }
    Runtime.getRuntime()
        .addShutdownHook(
            new Thread(
                () -> {
                  try {
                    viewer.close();
                  } catch (IOException e) {
                    System.err.println("Temporary files could not be deleted: " + e.getMessage());
                  }
                }));
    out.println("Open this address in a browser on this computer:");
    out.println();
    out.println("  " + viewer.address());
    out.println();
    out.println("Files stay on this computer. Press Ctrl+C to stop.");
    return -1;
  }

  private static int portNumber(String text) {
    try {
      int port = Integer.parseInt(text);
      if (port >= 0 && port <= 65535) return port;
    } catch (NumberFormatException e) {
      // Reported below.
    }
    throw new Wrong("\"" + text + "\" is not a port number.");
  }
}
