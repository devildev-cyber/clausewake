package clausewake.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MainTest {
  static final Path SAMPLE = Path.of("../samples/design-services");
  static final String AGREED = SAMPLE.resolve("agreed.pdf").toString();
  static final String FINAL = SAMPLE.resolve("final.pdf").toString();

  private final ByteArrayOutputStream out = new ByteArrayOutputStream();
  private final ByteArrayOutputStream err = new ByteArrayOutputStream();

  private int run(String... args) {
    return Main.run(
        List.of(args),
        new PrintStream(out, true, StandardCharsets.UTF_8),
        new PrintStream(err, true, StandardCharsets.UTF_8));
  }

  @Test
  void theSampleRanksTheWrongReferenceFirst() {
    assertEquals(1, run("compare", AGREED, FINAL));
    String text = out.toString(StandardCharsets.UTF_8);
    assertTrue(
        text.contains("1. 4.2 still says \"clause 5.1\", but that is a different clause now"),
        text);
    assertTrue(text.contains("now:    The Supplier will return all documents and Materials"), text);
    assertTrue(text.contains("(through \"Late Amount\" in 1.5)"), text);
  }

  @Test
  void theSameFileHasNoFindings() {
    assertEquals(0, run("compare", AGREED, AGREED));
    assertTrue(out.toString().startsWith("No differences"));
  }

  @Test
  void jsonHasTheSameFindings(@TempDir Path folder) throws Exception {
    Path file = folder.resolve("report.json");
    assertEquals(1, run("compare", AGREED, FINAL, "--json", file.toString()));
    var json = Json.MAPPER.readTree(Files.readAllBytes(file));
    assertEquals(Json.FORMAT, json.path("format").asInt());
    var first = json.path("findings").path(0);
    assertEquals("reference", first.path("kind").asText());
    assertEquals("certain", first.path("certainty").asText());
    assertEquals(2, first.path("now").path("highlights").path(0).path("page").asInt());
  }

  @Test
  void mistakesAreExplainedAndHaveTheirOwnStatus() {
    assertEquals(2, run());
    assertEquals(2, run("compare", AGREED));
    assertEquals(2, run("compare", AGREED, "missing.pdf"));
    assertEquals(2, run("compare", AGREED, FINAL, "--colour"));
    assertEquals(2, run("serve", "--port", "many"));
    assertEquals(2, run("dance"));
    String text = err.toString();
    assertTrue(text.contains("missing.pdf is not a file."), text);
    assertTrue(text.contains("There is no option --colour here."), text);
    assertTrue(text.contains("\"many\" is not a port number."), text);
    assertTrue(text.contains("There is no command \"dance\"."), text);
  }
}
