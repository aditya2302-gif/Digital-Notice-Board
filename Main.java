import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public class Main {
  static final int PORT = 8080;
  static final String DATA_FILE = "data/announcements.csv";
  static final List<Announcement> announcements = new ArrayList<>();

  public static void main(String[] args) throws Exception {
    loadData();

    HttpServer server = HttpServer.create(new InetSocketAddress(PORT), 0);
    server.createContext("/", Main::serveStatic);
    server.createContext("/api/announcements", Main::handleAnnouncements);
    server.setExecutor(null);
    server.start();

    System.out.println("Digital Notice Board started.");
    System.out.println("Open http://localhost:" + PORT);
    System.out.println("Admin page: http://localhost:" + PORT + "/admin.html");
  }

  // ---------------- OOP model ----------------
  static class Announcement {
    int id;
    String title;
    String description;
    String category;
    String date;
    boolean pinned;

    Announcement(int id, String title, String description,
                 String category, String date, boolean pinned) {
      this.id = id;
      this.title = title;
      this.description = description;
      this.category = category;
      this.date = date;
      this.pinned = pinned;
    }
  }

  // ---------------- API ----------------
  static void handleAnnouncements(HttpExchange ex) throws IOException {
    addCors(ex);

    if ("GET".equalsIgnoreCase(ex.getRequestMethod())) {
      sendJson(ex, getAnnouncementsJson());
      return;
    }

    if ("POST".equalsIgnoreCase(ex.getRequestMethod())) {
      String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
      Map<String, String> form = parseForm(body);

      String title = clean(form.get("title"));
      String description = clean(form.get("description"));
      String category = clean(form.get("category"));
      String date = clean(form.get("date"));
      boolean pinned = "true".equalsIgnoreCase(form.get("pinned"));

      if (title.isEmpty() || description.isEmpty() || category.isEmpty() || date.isEmpty()) {
        sendText(ex, 400, "All fields are required.");
        return;
      }

      synchronized (announcements) {
        int id = nextId();
        announcements.add(new Announcement(id, title, description, category, date, pinned));
        saveData();
      }

      sendJson(ex, "{\"success\":true,\"message\":\"Announcement added successfully\"}");
      return;
    }

    if ("DELETE".equalsIgnoreCase(ex.getRequestMethod())) {
      String query = ex.getRequestURI().getQuery();
      Map<String, String> params = parseForm(query == null ? "" : query);
      int id;
      try {
        id = Integer.parseInt(params.getOrDefault("id", "-1"));
      } catch (NumberFormatException e) {
        id = -1;
      }

      boolean removed = false;
      synchronized (announcements) {
        Iterator<Announcement> it = announcements.iterator();
        while (it.hasNext()) {
          if (it.next().id == id) {
            it.remove();
            removed = true;
            break;
          }
        }
        if (removed) saveData();
      }

      if (removed) sendJson(ex, "{\"success\":true}");
      else sendText(ex, 404, "Announcement not found.");
      return;
    }

    sendText(ex, 405, "Method not allowed.");
  }

  static String getAnnouncementsJson() {
    List<Announcement> copy;
    synchronized (announcements) {
      copy = new ArrayList<>(announcements);
    }

    copy.sort((a, b) -> {
      if (a.pinned != b.pinned) return Boolean.compare(b.pinned, a.pinned);
      return b.date.compareTo(a.date);
    });

    StringBuilder json = new StringBuilder("[");
    for (int i = 0; i < copy.size(); i++) {
      Announcement a = copy.get(i);
      if (i > 0) json.append(",");
      json.append("{")
        .append("\"id\":").append(a.id).append(",")
        .append("\"title\":\"").append(jsonEscape(a.title)).append("\",")
        .append("\"description\":\"").append(jsonEscape(a.description)).append("\",")
        .append("\"category\":\"").append(jsonEscape(a.category)).append("\",")
        .append("\"date\":\"").append(jsonEscape(a.date)).append("\",")
        .append("\"pinned\":").append(a.pinned)
        .append("}");
    }
    json.append("]");
    return json.toString();
  }

  // ---------------- File storage ----------------
  static void loadData() {
    try {
      Path path = Paths.get(DATA_FILE);
      if (!Files.exists(path)) {
        createSampleData();
        return;
      }

      List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
      for (int i = 1; i < lines.size(); i++) {
        String[] p = lines.get(i).split(",", -1);
        if (p.length >= 6) {
          announcements.add(new Announcement(
            Integer.parseInt(p[0]),
            fromCsv(p[1]),
            fromCsv(p[2]),
            fromCsv(p[3]),
            p[4],
            Boolean.parseBoolean(p[5])
          ));
        }
      }
    } catch (Exception e) {
      System.out.println("Could not load data: " + e.getMessage());
    }
  }

  static void createSampleData() {
    announcements.add(new Announcement(1, "Welcome to Digital Notice Board",
      "This is the college digital notice board.", "General",
      "2026-09-10", true));
    announcements.add(new Announcement(2, "Java FSD Project Submission",
      "Submit your Java FSD mini-project before the announced deadline.",
      "Academic", "2026-09-10", false));
    announcements.add(new Announcement(3, "Technical Event Registration",
      "Registrations are open for the upcoming technical event.",
      "Events", "2026-09-09", false));
    saveData();
  }

  static void saveData() {
    try {
      Files.createDirectories(Paths.get("data"));
      try (BufferedWriter w = Files.newBufferedWriter(Paths.get(DATA_FILE), StandardCharsets.UTF_8)) {
        w.write("id,title,description,category,date,pinned");
        w.newLine();
        for (Announcement a : announcements) {
          w.write(a.id + "," + csv(a.title) + "," + csv(a.description) + "," +
            csv(a.category) + "," + a.date + "," + a.pinned);
          w.newLine();
        }
      }
    } catch (IOException e) {
      System.out.println("Could not save data: " + e.getMessage());
    }
  }

  static String csv(String s) {
    return s.replace("\\", "\\\\").replace(",", "\\,").replace("\n", "\\n");
  }

  static String fromCsv(String s) {
    return s.replace("\\n", "\n").replace("\\,", ",").replace("\\\\", "\\");
  }

  // ---------------- Static files ----------------
  static void serveStatic(HttpExchange ex) throws IOException {
    String path = ex.getRequestURI().getPath();
    if (path.equals("/")) path = "/index.html";

    Path file = Paths.get("web" + path).normalize();
    if (!file.startsWith(Paths.get("web").toAbsolutePath().normalize()) && !file.toString().startsWith("web")) {
      sendText(ex, 403, "Forbidden");
      return;
    }

    if (!Files.exists(file) || Files.isDirectory(file)) {
      sendText(ex, 404, "Page not found.");
      return;
    }

    String type = "text/plain";
    if (path.endsWith(".html")) type = "text/html";
    else if (path.endsWith(".css")) type = "text/css";
    else if (path.endsWith(".js")) type = "application/javascript";

    ex.getResponseHeaders().set("Content-Type", type + "; charset=UTF-8");
    byte[] bytes = Files.readAllBytes(file);
    ex.sendResponseHeaders(200, bytes.length);
    try (OutputStream os = ex.getResponseBody()) {
      os.write(bytes);
    }
  }

  // ---------------- Helpers ----------------
  static int nextId() {
    return announcements.stream().mapToInt(a -> a.id).max().orElse(0) + 1;
  }

  static String clean(String s) {
    return s == null ? "" : s.trim();
  }

  static String jsonEscape(String s) {
    return s.replace("\\", "\\\\")
      .replace("\"", "\\\"")
      .replace("\n", "\\n")
      .replace("\r", "\\r");
  }

  static Map<String, String> parseForm(String body) {
    Map<String, String> map = new HashMap<>();
    if (body == null || body.isEmpty()) return map;

    for (String pair : body.split("&")) {
      String[] parts = pair.split("=", 2);
      String key = decode(parts[0]);
      String value = parts.length > 1 ? decode(parts[1]) : "";
      map.put(key, value);
    }
    return map;
  }

  static String decode(String s) {
    try {
      return URLDecoder.decode(s, StandardCharsets.UTF_8);
    } catch (Exception e) {
      return s;
    }
  }

  static void addCors(HttpExchange ex) {
    ex.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
  }

  static void sendJson(HttpExchange ex, String json) throws IOException {
    ex.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
    byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
    ex.sendResponseHeaders(200, bytes.length);
    try (OutputStream os = ex.getResponseBody()) {
      os.write(bytes);
    }
  }

  static void sendText(HttpExchange ex, int status, String text) throws IOException {
    ex.getResponseHeaders().set("Content-Type", "text/plain; charset=UTF-8");
    byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
    ex.sendResponseHeaders(status, bytes.length);
    try (OutputStream os = ex.getResponseBody()) {
      os.write(bytes);
    }
  }
}
