package ru.hackathon.friends.support;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/** HTTP-клиент тестов. userId передаётся в X-User-Id. */
public final class ApiClient {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final TestApp app;
    private final HttpClient http = HttpClient.newHttpClient();

    ApiClient(TestApp app) {
        this.app = app;
    }

    /** POST от имени пользователя userId. */
    public ApiResponse post(String path, String json, long userId) {
        return send(request(path).header("X-User-Id", Long.toString(userId)).POST(body(json)));
    }

    /** POST без X-User-Id, например регистрация. */
    public ApiResponse post(String path, String json) {
        return send(request(path).POST(body(json)));
    }

    /** GET от имени пользователя userId. */
    public ApiResponse get(String path, long userId) {
        return send(request(path).header("X-User-Id", Long.toString(userId)).GET());
    }

    /** GET без X-User-Id, например проверка 401. */
    public ApiResponse get(String path) {
        return send(request(path).GET());
    }

    /** DELETE от имени пользователя userId. */
    public ApiResponse delete(String path, long userId) {
        return send(request(path).header("X-User-Id", Long.toString(userId)).DELETE());
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(app.uri(path))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json");
    }

    private static HttpRequest.BodyPublisher body(String json) {
        return json == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json);
    }

    private ApiResponse send(HttpRequest.Builder builder) {
        try {
            HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            String raw = response.body();
            return new ApiResponse(response.statusCode(), raw.isEmpty() ? null : MAPPER.readTree(raw), raw);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(failure);
        }
    }
}
