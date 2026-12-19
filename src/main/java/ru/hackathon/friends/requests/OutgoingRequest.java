package ru.hackathon.friends.requests;

/** Исходящая заявка в ответе GET /friend-requests/outgoing. */
public record OutgoingRequest(long id, long recipientId, String status) {
}
