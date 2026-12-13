package ru.hackathon.friends.requests;

/** Тело POST /friend-requests. Long, чтобы отличить отсутствие поля от числа. */
public record CreateFriendRequest(Long recipientId) {
}
