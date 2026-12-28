package clausewake.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ViewerTest {
  private Viewer viewer;
  private HttpClient client;
  private String base;
  private String cookie;

  @BeforeEach
  void start() throws Exception {
    viewer = new Viewer(0);
    viewer.start();
    client = HttpClient.newHttpClient();
    base = viewer.address().replaceAll("/\\?.*", "");
    var welcome =
        client.send(
            HttpRequest.newBuilder(URI.create(viewer.address())).build(),
            HttpResponse.BodyHandlers.ofString());
    assertEquals(303, welcome.statusCode());
    cookie = welcome.headers().firstValue("Set-Cookie").orElseThrow();
    assertTrue(cookie.contains("HttpOnly") && cookie.contains("SameSite=Strict"), cookie);
    cookie = cookie.replaceAll(";.*", "");
  }

  @AfterEach
  void stop() throws Exception {
    client.close();
    viewer.close();
  }

  private HttpResponse<byte[]> send(HttpRequest.Builder request) throws Exception {
    return client.send(
        request.timeout(Duration.ofSeconds(20)).build(), HttpResponse.BodyHandlers.ofByteArray());
  }

  private HttpRequest.Builder to(String path) {
    return HttpRequest.newBuilder(URI.create(base + path)).header("Cookie", cookie);
  }

  private HttpResponse<byte[]> post(String path, byte[] body) throws Exception {
    return send(
        to(path).header("X-Clausewake", "1").POST(HttpRequest.BodyPublishers.ofByteArray(body)));
  }

  private String upload(String file) throws Exception {
    var answer = post("/api/files?name=my%20contract.pdf", Files.readAllBytes(Path.of(file)));
    assertEquals(200, answer.statusCode(), new String(answer.body()));
    JsonNode json = Json.MAPPER.readTree(answer.body());
    assertEquals("my contract.pdf", json.path("name").asText());
    return json.path("id").asText();
  }

  @Test
  void comparesTwoUploadedFilesAndDrawsTheirPages() throws Exception {
    assertEquals(204, send(to("/api/comparison")).statusCode());
    String request =
        "{\"old\":\"" + upload(MainTest.AGREED) + "\",\"new\":\"" + upload(MainTest.FINAL) + "\"}";
    var answer = post("/api/comparison", request.getBytes());
    assertEquals(200, answer.statusCode());
    JsonNode json = Json.MAPPER.readTree(answer.body());
    assertEquals("reference", json.path("findings").path(0).path("kind").asText());

    // The result is still there after a reload.
    assertEquals(200, send(to("/api/comparison")).statusCode());

    var page = send(to("/api/files/" + json.path("oldId").asText() + "/pages/1.png"));
    assertEquals(200, page.statusCode());
    var image = ImageIO.read(new ByteArrayInputStream(page.body()));
    assertEquals(595 * 2, image.getWidth(), 2);
    assertEquals(
        404, send(to("/api/files/" + json.path("oldId").asText() + "/pages/99.png")).statusCode());
  }

  @Test
  void refusesRequestsWithoutTheKeyOrFromElsewhere() throws Exception {
    assertEquals(
        403, send(HttpRequest.newBuilder(URI.create(base + "/api/comparison"))).statusCode());
    assertEquals(403, send(HttpRequest.newBuilder(URI.create(base + "/?key=wrong"))).statusCode());
    // Without the header that only the viewer sends.
    assertEquals(
        403, send(to("/api/files").POST(HttpRequest.BodyPublishers.ofString("x"))).statusCode());
  }

  @Test
  void anotherHostNameIsRefused() throws Exception {
    int port = URI.create(base).getPort();
    try (var socket = new java.net.Socket("127.0.0.1", port)) {
      String request =
          "GET /api/comparison HTTP/1.1\r\nHost: contracts.example:"
              + port
              + "\r\nCookie: "
              + cookie
              + "\r\nConnection: close\r\n\r\n";
      socket.getOutputStream().write(request.getBytes());
      assertTrue(new String(socket.getInputStream().readAllBytes()).startsWith("HTTP/1.1 403"));
    }
  }

  @Test
  void badFilesAreExplained() throws Exception {
    var answer = post("/api/files?name=notes.pdf", "not a PDF".getBytes());
    assertEquals(422, answer.statusCode());
    String message = Json.MAPPER.readTree(answer.body()).path("error").asText();
    assertTrue(message.startsWith("notes.pdf could not be opened"), message);
    assertFalse(message.contains("upload-"), message);

    assertEquals(413, post("/api/files", new byte[Viewer.MAX_BYTES + 1]).statusCode());
    assertEquals(400, post("/api/comparison", "{".getBytes()).statusCode());
    assertEquals(404, post("/api/comparison", "{}".getBytes()).statusCode());
  }

  @Test
  void filesOutsideTheViewerCannotBeRead() throws Exception {
    for (String path :
        new String[] {"/../clausewake/app/Main.class", "/%2e%2e/x", "/nothing.js", "/api/x"}) {
      assertEquals(404, send(to(path)).statusCode(), path);
    }
  }
}
