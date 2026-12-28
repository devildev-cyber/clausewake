package clausewake.read;

import java.io.IOException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.util.Matrix;

/** Writes small PDFs line by line, so that a test controls every line break. */
final class Pdfs implements AutoCloseable {
  final PDDocument document = new PDDocument();
  private PDPageContentStream page;
  private float y;

  Pdfs page() throws IOException {
    endPage();
    var sheet = new PDPage(PDRectangle.A4);
    document.addPage(sheet);
    page = new PDPageContentStream(document, sheet);
    y = 760;
    return this;
  }

  private void endPage() throws IOException {
    if (page != null) page.close();
    page = null;
  }

  Pdfs text(float x, float y, String text) throws IOException {
    return text(x, y, 11, 0, text);
  }

  Pdfs text(float x, float y, float size, double degrees, String text) throws IOException {
    page.beginText();
    page.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), size);
    page.setTextMatrix(Matrix.getRotateInstance(Math.toRadians(degrees), x, y));
    page.showText(text);
    page.endText();
    return this;
  }

  /** The lines of one paragraph, all starting at the left margin. */
  Pdfs paragraph(String... lines) throws IOException {
    for (String line : lines) {
      text(60, y, line);
      y -= 14;
    }
    y -= 9;
    return this;
  }

  Contract read() throws IOException, UnreadableContract {
    endPage();
    return ContractReader.read(document);
  }

  @Override
  public void close() throws IOException {
    endPage();
    document.close();
  }
}
