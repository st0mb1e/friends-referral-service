package ru.hackathon.friends.requests;

public record OutgoingRequest(long id, long recipientId, String status) {
}
