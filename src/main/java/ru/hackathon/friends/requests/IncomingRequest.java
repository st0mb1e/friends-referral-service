package ru.hackathon.friends.requests;

/** Входящая заявка в ответе GET /friend-requests/incoming. */
public record IncomingRequest(long id, long senderId, String status) {
}
