package ru.hackathon.friends.http;

public record Response(int status, Object body) {
    public static Response ok(Object body) {
        return new Response(200, body);
    }

    public static Response noContent() {
        return new Response(204, null);
    }
}
