package ru.hackathon.friends.http;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RouterTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient client = HttpClient.newHttpClient();
    private HttpServer server;

    @BeforeEach
    void startServer() throws IOException {
        Router router = new Router(id -> id == 1);
        router.publicRoute("POST", "/payload", request -> Response.ok(request.json(Payload.class)));
        router.protectedRoute("GET", "/private/{id}", request -> Response.ok(Map.of(
                "userId", request.userId(),
                "id", request.pathId("id")
        )));
        router.protectedRoute("DELETE", "/private/{id}", request -> Response.noContent());
        router.publicRoute("GET", "/query", request -> Response.ok(Map.of(
                "ref", request.query("ref").orElse("<нет>")
        )));

        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", router);
        server.start();
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void acceptsJsonWithoutIdentityAndRejectsMalformedBodies() throws Exception {
        var valid = post("{\"login\":\"Ирина\"}");
        assertEquals(200, valid.statusCode());
        assertEquals("Ирина", mapper.readTree(valid.body()).get("login").asText());
        for (String body : List.of("{", "null", "{\"login\":\"ira\"} {}")) {
            assertError(400, "invalid_json", post(body));
        }
    }

    @Test
    void checksIdentityAndParsesPathParameters() throws Exception {
        var valid = send(request("/private/7").header("x-user-id", "1").GET());
        assertEquals(200, valid.statusCode());
        assertEquals(mapper.readTree("{\"userId\":1,\"id\":7}"), mapper.readTree(valid.body()));

        assertError(401, "invalid_user_id", send(request("/private/7").GET()));
        for (String id : List.of("0", "2", "wrong", "9223372036854775808")) {
            assertError(401, "invalid_user_id", send(request("/private/7").header("X-User-Id", id).GET()));
        }
        assertError(401, "invalid_user_id", send(request("/private/7")
                .header("X-User-Id", "1").header("X-User-Id", "1").GET()));
        assertError(400, "invalid_id", send(request("/private/invalid").header("X-User-Id", "1").GET()));
    }

    @Test
    void returnsMethodErrorsAndEmptyResponses() throws Exception {
        var wrongMethod = send(request("/payload").GET());
        assertError(405, "method_not_allowed", wrongMethod);
        assertEquals("POST", wrongMethod.headers().firstValue("Allow").orElseThrow());
        assertError(404, "route_not_found", send(request("/missing").GET()));

        var deleted = send(request("/private/7").header("X-User-Id", "1").DELETE());
        assertEquals(204, deleted.statusCode());
        assertEquals("", deleted.body());
    }

    @Test
    void readsDecodedQueryParameters() throws Exception {
        assertEquals("DEMO 01", readRef("/query?x=1&ref=DEMO%2001"));
        assertEquals("A+B&C=D", readRef("/query?r%65f=A%2BB%26C%3DD&ref=ignored"));
        assertEquals("", readRef("/query?ref"));
        assertEquals("<нет>", readRef("/query"));
    }

    private String readRef(String path) throws IOException, InterruptedException {
        var response = send(request(path).GET());
        assertEquals(200, response.statusCode());
        return mapper.readTree(response.body()).get("ref").asText();
    }

    private HttpResponse<String> post(String body) throws IOException, InterruptedException {
        return send(request("/payload").POST(HttpRequest.BodyPublishers.ofString(body)));
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path))
                .timeout(Duration.ofSeconds(5));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private void assertError(int status, String code, HttpResponse<String> response) throws IOException {
        assertEquals(status, response.statusCode());
        var body = mapper.readTree(response.body());
        assertEquals(code, body.get("code").asText());
        assertTrue(body.get("message").isTextual());
        assertEquals(List.of("code", "message"), fieldNames(body));
    }

    record Payload(String login) {}

    private static List<String> fieldNames(JsonNode body) {
        List<String> result = new ArrayList<>();
        body.fieldNames().forEachRemaining(result::add);
        return result;
    }
}
