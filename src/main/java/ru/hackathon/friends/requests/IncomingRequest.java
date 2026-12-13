package ru.hackathon.friends.requests;

public record IncomingRequest(long id, long senderId, String status) {
}
