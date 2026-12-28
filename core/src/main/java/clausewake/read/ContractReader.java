package clausewake.read;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;

/** Reads a single-column PDF into a contract. */
public final class ContractReader {

  private ContractReader() {}

  public static Contract read(Path file) throws IOException, UnreadableContract {
    if (!Files.isRegularFile(file)) throw new UnreadableContract(file + " is not a file.");
    try (PDDocument document = open(file)) {
      return read(document);
    }
  }

  /** Open a PDF, or explain why it cannot be opened. The caller closes it. */
  public static PDDocument open(Path file) throws UnreadableContract {
    String name = String.valueOf(file.getFileName());
    try {
      return Loader.loadPDF(file.toFile());
    } catch (InvalidPasswordException e) {
      throw new UnreadableContract(
          name + " is protected with a password. Save a copy without the password and try again.",
          e);
    } catch (IOException e) {
      throw new UnreadableContract(name + " could not be opened as a PDF: " + e.getMessage(), e);
    }
  }

  public static Contract read(PDDocument document) throws IOException, UnreadableContract {
    int count = document.getNumberOfPages();
    if (count == 0) throw new UnreadableContract("The PDF has no pages.");
    var extractor = new LineExtractor();
    extractor.getText(document);

    var notices = new ArrayList<String>();
    List<Integer> empty = extractor.pagesWithoutText();
    if (empty.size() == count) {
      throw new UnreadableContract(
          "The PDF contains no text, only pictures or empty pages. It is probably a scan. "
              + "Clausewake cannot read scanned pages.");
    }
    if (!empty.isEmpty()) {
      notices.add(
          "No text was found on page "
              + String.join(", ", empty.stream().map(String::valueOf).toList())
              + ". A scanned page would look like this, so compare it by eye.");
    }
    List<Integer> columns = extractor.pagesWithColumns();
    if (!columns.isEmpty()) {
      notices.add(
          "Page "
              + String.join(", ", columns.stream().map(String::valueOf).toList())
              + " seems to have columns or a table. Text there may be read in the wrong order.");
    }

    var setAside = new ArrayList<>(extractor.setAside());
    List<Line> body = PageFurniture.remove(extractor.lines(), count, setAside);
    List<Unit> units = new ClauseBuilder(notices).build(body);
    if (units.stream().noneMatch(u -> !u.number().isEmpty())) {
      notices.add(
          "No numbered clauses were found. The document is compared as one piece of text, and references "
              + "cannot be checked.");
    }
    return new Contract(extractor.pages(), units, setAside, notices);
  }
}
