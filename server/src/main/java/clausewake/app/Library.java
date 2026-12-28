package clausewake.app;

import clausewake.read.Contract;
import clausewake.read.ContractReader;
import clausewake.read.UnreadableContract;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import javax.imageio.ImageIO;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

/**
 * The PDFs that the viewer works with. Uploaded files are kept in a private temporary folder and
 * deleted when the program ends or when newer files take their place.
 */
final class Library implements AutoCloseable {
  static final int MAX_PAGES = 600;
  private static final int MAX_FILES = 6;
  private static final double MAX_PIXELS = 6_000_000;
  private static final float SCALE = 2;

  /** One opened PDF. PDFBox documents must not be used by two threads at once. */
  static final class Item {
    final String id = UUID.randomUUID().toString();
    final String name;
    final Contract contract;
    private final PDDocument document;
    private final Path ownCopy;

    private Item(String name, Contract contract, PDDocument document, Path ownCopy) {
      this.name = name;
      this.contract = contract;
      this.document = document;
      this.ownCopy = ownCopy;
    }

    private synchronized void close() throws IOException {
      document.close();
      if (ownCopy != null) Files.deleteIfExists(ownCopy);
    }
  }

  private final Map<String, Item> items = new LinkedHashMap<>();
  private final Semaphore drawing = new Semaphore(2);
  private Path folder;

  static {
    ImageIO.setUseCache(false); // Drawn pages stay in memory instead of passing through a file.
  }

  /** Add a file that belongs to the user. It is read, never changed. */
  Item open(Path file) throws IOException, UnreadableContract {
    return add(file, String.valueOf(file.getFileName()), false);
  }

  /** Add an uploaded file. */
  Item upload(byte[] bytes, String name) throws IOException, UnreadableContract {
    synchronized (this) {
      if (folder == null) folder = Files.createTempDirectory("clausewake-");
    }
    Path copy = Files.createTempFile(folder, "upload-", ".pdf");
    boolean added = false;
    try {
      Files.write(copy, bytes);
      Item item = add(copy, name, true);
      added = true;
      return item;
    } catch (UnreadableContract e) {
      throw new UnreadableContract(e.getMessage().replace(copy.getFileName().toString(), name), e);
    } finally {
      if (!added) Files.deleteIfExists(copy);
    }
  }

  private Item add(Path file, String name, boolean own) throws IOException, UnreadableContract {
    PDDocument document = ContractReader.open(file);
    boolean added = false;
    try {
      if (document.getNumberOfPages() > MAX_PAGES) {
        throw new UnreadableContract(
            name
                + " has "
                + document.getNumberOfPages()
                + " pages. The limit is "
                + MAX_PAGES
                + ".");
      }
      var item = new Item(name, ContractReader.read(document), document, own ? file : null);
      synchronized (this) {
        items.put(item.id, item);
        while (items.size() > MAX_FILES) {
          Item oldest = items.values().iterator().next();
          items.remove(oldest.id);
          oldest.close();
        }
      }
      added = true;
      return item;
    } finally {
      if (!added) document.close();
    }
  }

  synchronized Item get(String id) {
    return items.get(id);
  }

  /** Draw a page, counted from 1. */
  byte[] png(Item item, int page) throws IOException, InterruptedException {
    drawing.acquire();
    try {
      BufferedImage image;
      synchronized (item) {
        var size = item.contract.pages().get(page - 1);
        double fits = Math.sqrt(MAX_PIXELS / Math.max(1, size.width() * size.height()));
        image =
            new PDFRenderer(item.document)
                .renderImage(page - 1, (float) Math.min(SCALE, fits), ImageType.RGB);
      }
      var out = new ByteArrayOutputStream();
      ImageIO.write(image, "png", out);
      return out.toByteArray();
    } finally {
      drawing.release();
    }
  }

  @Override
  public synchronized void close() throws IOException {
    for (Item item : items.values()) item.close();
    items.clear();
    if (folder != null) Files.deleteIfExists(folder);
    folder = null;
  }
}
