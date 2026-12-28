package clausewake.app;

import clausewake.compare.Comparison;
import clausewake.read.UnreadableContract;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Serves the viewer to a browser on the same computer.
 *
 * <p>Contracts are private, so three things guard them. The server only listens on the loopback
 * address. Every request needs a key that is part of the printed address and is then kept in a
 * cookie. Requests that name another host are refused, so that a web page cannot reach the server
 * through a name of its own.
 */
final class Viewer implements AutoCloseable {
  static final int MAX_BYTES = 30 * 1024 * 1024;

  private static final Pattern PAGE =
      Pattern.compile("/api/files/([0-9a-f-]{36})/pages/(\\d{1,4})\\.png");
  private static final Map<String, String> TYPES =
      Map.of(
          "html", "text/html; charset=utf-8",
          "js", "text/javascript; charset=utf-8",
          "css", "text/css; charset=utf-8",
          "svg", "image/svg+xml");

  private final HttpServer server;
  private final ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor();
  private final Library library = new Library();
  private final String key;
  private final int port;

  /** The comparison that the viewer shows after a reload. */
  private volatile byte[] latest;

  /** An answer that is not the requested one. */
  private static final class Refused extends Exception {
    private static final long serialVersionUID = 1L;
    final int status;

    Refused(int status, String message) {
      super(message);
      this.status = status;
    }
  }

  /**
   * @param port zero for any free port
   */
  Viewer(int port) throws IOException {
    server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0);
    this.port = server.getAddress().getPort();
    var random = new byte[16];
    new SecureRandom().nextBytes(random);
    key = HexFormat.of().formatHex(random);
    server.createContext("/", this::handle);
    server.setExecutor(threads);
  }

  String address() {
    return "http://127.0.0.1:" + port + "/?key=" + key;
  }

  void start() {
    server.start();
  }

  void show(Path old, Path now) throws IOException, UnreadableContract {
    compare(library.open(old), library.open(now));
  }

  @Override
  public void close() throws IOException {
    server.stop(0);
    threads.shutdownNow();
    library.close();
  }

  private byte[] compare(Library.Item old, Library.Item now) throws JsonProcessingException {
    var report = Comparison.compare(old.contract, now.contract);
    ObjectNode root = Json.tree(report, old.name, now.name);
    root.put("oldId", old.id);
    root.put("newId", now.id);
    latest = Json.MAPPER.writeValueAsBytes(root);
    return latest;
  }

  private void handle(HttpExchange exchange) throws IOException {
    try (exchange) {
      try {
        answer(exchange);
      } catch (Refused e) {
        fail(exchange, e.status, e.getMessage());
      } catch (UnreadableContract e) {
        fail(exchange, 422, e.getMessage());
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      } catch (RuntimeException e) {
        e.printStackTrace();
        fail(exchange, 500, "Clausewake failed because of a mistake in the program: " + e);
      }
    }
  }

  private void answer(HttpExchange x)
      throws IOException, Refused, UnreadableContract, InterruptedException {
    String host = x.getRequestHeaders().getFirst("Host");
    if (!("127.0.0.1:" + port).equals(host) && !("localhost:" + port).equals(host)) {
      throw new Refused(403, "Open the address that Clausewake printed.");
    }
    String path = x.getRequestURI().getPath();
    String method = x.getRequestMethod();
    if (path.equals("/") && same(parameter(x, "key"), key)) {
      x.getResponseHeaders()
          .add("Set-Cookie", cookieName() + "=" + key + "; HttpOnly; SameSite=Strict; Path=/");
      x.getResponseHeaders().add("Location", "/");
      x.sendResponseHeaders(303, -1);
      return;
    }
    if (!same(cookie(x), key)) {
      throw new Refused(
          403,
          "Open the complete address that Clausewake printed. It contains a key for this session.");
    }

    if (method.equals("GET") && path.equals("/api/comparison")) {
      byte[] body = latest;
      if (body == null) x.sendResponseHeaders(204, -1);
      else send(x, 200, "application/json", body);
      return;
    }
    Matcher page = PAGE.matcher(path);
    if (method.equals("GET") && page.matches()) {
      Library.Item item = library.get(page.group(1));
      int number = Integer.parseInt(page.group(2));
      if (item == null || number < 1 || number > item.contract.pages().size()) {
        throw new Refused(404, "This page is not available any more. Compare the files again.");
      }
      x.getResponseHeaders().add("Cache-Control", "private, max-age=3600");
      send(x, 200, "image/png", library.png(item, number));
      return;
    }
    if (method.equals("POST") && path.startsWith("/api/")) {
      // A form on another web page cannot set this header.
      if (x.getRequestHeaders().getFirst("X-Clausewake") == null) {
        throw new Refused(403, "The request does not come from the viewer.");
      }
      if (path.equals("/api/files")) {
        upload(x);
        return;
      }
      if (path.equals("/api/comparison")) {
        compare(x);
        return;
      }
    }
    if (method.equals("GET") && !path.startsWith("/api/")) {
      asset(x, path.equals("/") ? "/index.html" : path);
      return;
    }
    throw new Refused(404, "There is nothing at this address.");
  }

  private void upload(HttpExchange x) throws IOException, Refused, UnreadableContract {
    String name = parameter(x, "name");
    if (name == null || name.isBlank()) name = "contract.pdf";
    byte[] bytes = body(x, MAX_BYTES);
    Library.Item item = library.upload(bytes, name.replaceAll("[\\p{Cntrl}/\\\\]", "_"));
    ObjectNode answer = Json.MAPPER.createObjectNode();
    answer.put("id", item.id).put("name", item.name).put("pages", item.contract.pages().size());
    send(x, 200, "application/json", Json.MAPPER.writeValueAsBytes(answer));
  }

  private void compare(HttpExchange x) throws IOException, Refused {
    JsonNode request;
    try {
      request = Json.MAPPER.readTree(body(x, 10_000));
    } catch (JsonProcessingException e) {
      throw new Refused(400, "The request is not valid JSON.");
    }
    Library.Item old = library.get(request.path("old").asText());
    Library.Item now = library.get(request.path("new").asText());
    if (old == null || now == null) throw new Refused(404, "Choose the two files again.");
    send(x, 200, "application/json", compare(old, now));
  }

  private static byte[] body(HttpExchange x, int limit) throws IOException, Refused {
    byte[] bytes = x.getRequestBody().readNBytes(limit + 1);
    if (bytes.length > limit) {
      throw new Refused(413, "The file is larger than " + limit / (1024 * 1024) + " MB.");
    }
    return bytes;
  }

  private void asset(HttpExchange x, String path) throws IOException, Refused {
    if (!path.matches("(/[A-Za-z0-9_-]+(\\.[A-Za-z0-9_-]+)*)+"))
      throw new Refused(404, "There is no such file.");
    try (InputStream in = Viewer.class.getResourceAsStream("/web" + path)) {
      if (in == null) {
        throw new Refused(
            404,
            path.equals("/index.html")
                ? "The viewer is missing in this build. Run \"npm ci && npm run build\" in web/ and build again."
                : "There is no such file.");
      }
      String type =
          TYPES.getOrDefault(path.substring(path.lastIndexOf('.') + 1), "application/octet-stream");
      send(x, 200, type, in.readAllBytes());
    }
  }

  /**
   * Read what is left of an upload, or the browser reports a broken connection instead of the
   * message. InputStream.skip must not be used here: this stream passes it on to the connection,
   * which then waits for bytes that never come.
   */
  private static void drain(InputStream in) throws IOException {
    var buffer = new byte[64 * 1024];
    long left = 4L * MAX_BYTES;
    for (int n = 0; n >= 0 && left > 0; left -= n) n = in.read(buffer);
  }

  private static void fail(HttpExchange x, int status, String message) throws IOException {
    drain(x.getRequestBody());
    boolean api = x.getRequestURI().getPath().startsWith("/api/");
    byte[] body =
        api
            ? Json.MAPPER.writeValueAsBytes(Map.of("error", message))
            : message.getBytes(StandardCharsets.UTF_8);
    send(x, status, api ? "application/json" : "text/plain; charset=utf-8", body);
  }

  private static void send(HttpExchange x, int status, String type, byte[] body)
      throws IOException {
    var headers = x.getResponseHeaders();
    headers.set("Content-Type", type);
    headers.set("X-Content-Type-Options", "nosniff");
    headers.set("Referrer-Policy", "no-referrer");
    headers.set("Cross-Origin-Resource-Policy", "same-origin");
    headers.set(
        "Content-Security-Policy",
        "default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self'; "
            + "connect-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'");
    if (!headers.containsKey("Cache-Control")) headers.set("Cache-Control", "no-store");
    x.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
    x.getResponseBody().write(body);
  }

  /** Cookies are shared between ports, so the name says which server it belongs to. */
  private String cookieName() {
    return "clausewake-" + port;
  }

  private String cookie(HttpExchange x) {
    for (String header : x.getRequestHeaders().getOrDefault("Cookie", java.util.List.of())) {
      for (String part : header.split(";")) {
        String[] pair = part.strip().split("=", 2);
        if (pair.length == 2 && pair[0].equals(cookieName())) return pair[1];
      }
    }
    return null;
  }

  private static boolean same(String given, String expected) {
    return given != null
        && MessageDigest.isEqual(
            given.getBytes(StandardCharsets.UTF_8), expected.getBytes(StandardCharsets.UTF_8));
  }

  private static String parameter(HttpExchange x, String name) throws Refused {
    String query = x.getRequestURI().getRawQuery();
    if (query == null) return null;
    for (String part : query.split("&")) {
      String[] pair = part.split("=", 2);
      if (pair.length != 2 || !pair[0].equals(name)) continue;
      try {
        return URLDecoder.decode(pair[1], StandardCharsets.UTF_8);
      } catch (IllegalArgumentException e) {
        throw new Refused(400, "The address is not valid.");
      }
    }
    return null;
  }
}
