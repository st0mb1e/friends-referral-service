package ru.hackathon.friends.http;

/** Ответ обработчика. Router сериализует тело в JSON. */
public record Response(int status, Object body) {
    /** Ответ 200 с телом. */
    public static Response ok(Object body) {
        return new Response(200, body);
    }

    /** Ответ 204 без тела. */
    public static Response noContent() {
        return new Response(204, null);
    }
}
