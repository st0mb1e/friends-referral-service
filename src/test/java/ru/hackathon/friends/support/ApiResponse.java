package ru.hackathon.friends.support;

import com.fasterxml.jackson.databind.JsonNode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Ответ сервиса: статус и тело как дерево JSON (null для 204). */
public record ApiResponse(int status, JsonNode body, String raw) {
    public ApiResponse assertStatus(int expected) {
        assertEquals(expected, status, () -> "Неожиданный статус, тело: " + raw);
        return this;
    }

    /** Статус, код ошибки и непустое сообщение. */
    public ApiResponse assertError(int expectedStatus, String expectedCode) {
        assertStatus(expectedStatus);
        assertEquals(expectedCode, body.path("code").asText(), () -> "Тело: " + raw);
        assertTrue(raw.startsWith("{\"code\":"), () -> "Ошибка должна начинаться с поля code: " + raw);
        assertTrue(body.path("message").isTextual() && !body.path("message").asText().isBlank(), () -> "Тело: " + raw);
        return this;
    }

    public long id() {
        return body.path("id").asLong();
    }
}
