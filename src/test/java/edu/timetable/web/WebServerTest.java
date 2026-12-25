package edu.timetable.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.sun.net.httpserver.HttpServer;
import edu.timetable.dao.DataStore;
import edu.timetable.dao.Database;
import edu.timetable.service.TimetableService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Drives the web API over real HTTP against an in-memory database loaded with the sample department. */
class WebServerTest {
    private HttpServer server;
    private String base;
    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeEach
    void start() throws Exception {
        TimetableService service = new TimetableService(new DataStore(Database.inMemory("web-" + UUID.randomUUID())));
        service.replaceWithSampleData();
        server = WebServer.start(service, 0);
        base = "http://localhost:" + server.getAddress().getPort();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private HttpResponse<String> call(String method, String path, String json) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + path));
        b.method(method, json == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json));
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    /** A request as another website's page would cause it: the browser names that site in Origin. */
    private int statusFrom(String origin, String method, String path) throws Exception {
        HttpRequest r = HttpRequest.newBuilder(URI.create(base + path)).header("Origin", origin)
                .method(method, HttpRequest.BodyPublishers.noBody()).build();
        return http.send(r, HttpResponse.BodyHandlers.ofString()).statusCode();
    }

    /** The first line of the answer to a request made under another host name (HttpClient does not let one be set). */
    private String statusLineFor(String host) throws Exception {
        try (Socket s = new Socket("127.0.0.1", server.getAddress().getPort())) {
            s.getOutputStream().write(("GET /api/faculty HTTP/1.1\r\nHost: " + host + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            return new String(s.getInputStream().readAllBytes(), StandardCharsets.UTF_8).lines().findFirst().orElse("");
        }
    }

    private JsonNode json(HttpResponse<String> r) throws Exception {
        return Http.JSON.readTree(r.body());
    }

    @Test
    void servesThePageAndTheSummary() throws Exception {
        HttpResponse<String> page = call("GET", "/", null);
        assertEquals(200, page.statusCode());
        assertTrue(page.body().contains("<title>SlotWise</title>"));
        assertEquals(404, call("GET", "/../pom.xml", null).statusCode());

        JsonNode s = json(call("GET", "/api/summary", null));
        assertEquals("SlotWise", s.get("app").asText());
        assertEquals(126, s.get("counts").get("meetings").asInt());
        assertEquals(4, s.get("counts").get("labGroups").asInt());

        // Other websites open in the same browser may not use the API: this one would replace all data.
        assertEquals(204, call("DELETE", "/api/courses/" + json(call("GET", "/api/courses", null)).get(0).get("id").asInt(), null).statusCode());
        assertEquals(403, statusFrom("https://another-site.example", "POST", "/api/sample"));
        assertEquals(403, statusFrom("null", "POST", "/api/sample"));
        assertEquals(403, statusFrom("http://localhost:1", "POST", "/api/sample"), "another program on this computer");
        assertEquals(48, json(call("GET", "/api/summary", null)).get("counts").get("courses").asInt(), "nothing was replaced");
        assertEquals(200, statusFrom(base, "POST", "/api/sample"), "its own page may");
        String port = ":" + server.getAddress().getPort();
        assertTrue(statusLineFor("another-site.example" + port).contains(" 403"));
        assertTrue(statusLineFor("localhost.another-site.example" + port).contains(" 403"));
        assertTrue(statusLineFor("127.0.0.1" + port).contains(" 200"));

        assertEquals(8080, WebServer.port(List.of("--web")));
        assertEquals(9000, WebServer.port(List.of("--port", "9000")));
        for (String bad : List.of("abc", "70000", "-5", "")) assertEquals(-1, WebServer.port(List.of("--port", bad)), bad);
        assertEquals(-1, WebServer.port(List.of("--port")));
    }

    @Test
    void crudValidatesAndExplainsRefusals() throws Exception {
        HttpResponse<String> created = call("POST", "/api/rooms", "{\"code\":\"LH-9\",\"building\":\"New\",\"capacity\":80,\"type\":\"LECTURE\"}");
        assertEquals(200, created.statusCode());
        int id = json(created).get("id").asInt();
        assertEquals(200, call("PUT", "/api/rooms/" + id, "{\"code\":\"LH-9\",\"building\":\"Old\",\"capacity\":90,\"type\":\"LAB\"}").statusCode());
        assertEquals(204, call("DELETE", "/api/rooms/" + id, null).statusCode());
        HttpResponse<String> gone = call("PUT", "/api/rooms/" + id, "{\"code\":\"LH-9\",\"building\":\"Old\",\"capacity\":90,\"type\":\"LAB\"}");
        assertEquals(404, gone.statusCode(), "saving a deleted room must not look like a save");
        assertEquals("That room no longer exists. It was deleted in the meantime.", json(gone).get("error").asText());

        HttpResponse<String> bad = call("POST", "/api/rooms", "{\"code\":\"\",\"building\":\"X\",\"capacity\":10,\"type\":\"LECTURE\"}");
        assertEquals(400, bad.statusCode());
        assertEquals("Enter a room code.", json(bad).get("error").asText());

        HttpResponse<String> tooLong = call("POST", "/api/rooms", "{\"code\":\"" + "X".repeat(40) + "\",\"building\":\"X\",\"capacity\":10,\"type\":\"LECTURE\"}");
        assertEquals(400, tooLong.statusCode());
        assertEquals("The room code can have at most 32 characters; this one has 40.", json(tooLong).get("error").asText());
        assertEquals(400, call("POST", "/api/rooms", "null").statusCode());

        HttpResponse<String> dup = call("POST", "/api/rooms", "{\"code\":\"LH-101\",\"building\":\"X\",\"capacity\":10,\"type\":\"LECTURE\"}");
        assertEquals(409, dup.statusCode());

        int cse1a = 0;
        for (JsonNode b : json(call("GET", "/api/batches", null))) if (b.get("name").asText().equals("CSE-1A")) cse1a = b.get("id").asInt();
        HttpResponse<String> refused = call("DELETE", "/api/batches/" + cse1a, null);
        assertEquals(409, refused.statusCode());
        assertTrue(json(refused).get("error").asText().contains("still has courses or lab groups"));
    }

    @Test
    void generatesAndShowsATimetable() throws Exception {
        // A refused request changes nothing, not even the week that came with it.
        assertEquals(400, call("POST", "/api/generate", "{\"days\":3,\"timeLimitSeconds\":0}").statusCode());
        assertEquals(400, call("POST", "/api/generate", "{\"days\":3,\"idleGap\":1e999}").statusCode());
        assertEquals(5, json(call("GET", "/api/summary", null)).get("week").get("days").asInt());

        assertEquals(200, call("POST", "/api/generate", "{\"iterations\":50000}").statusCode());
        JsonNode st = json(call("GET", "/api/generate", null));
        for (int i = 0; i < 300 && st.get("running").asBoolean(); i++) {
            Thread.sleep(100);
            st = json(call("GET", "/api/generate", null));
        }
        assertEquals("SUCCESS", st.get("outcome").asText(), st.toString());
        int run = st.get("runId").asInt();

        JsonNode grid = json(call("GET", "/api/runs/" + run + "/grid?view=batch", null));
        assertTrue(grid.get("status").get("valid").asBoolean());
        assertEquals(126, grid.get("status").get("placed").asInt());
        assertEquals(5, grid.get("rows").size());
        assertEquals(10, grid.get("subjects").size());

        HttpResponse<String> csv = call("GET", "/api/runs/" + run + "/csv", null);
        assertEquals(200, csv.statusCode());
        assertTrue(csv.headers().firstValue("Content-Disposition").orElse("").contains("attachment"));
        assertTrue(csv.body().startsWith("\uFEFFBatch,Day,Period,"));
        assertEquals(400, call("GET", "/api/runs/" + run + "/grid?view=nonsense", null).statusCode());
    }
}
