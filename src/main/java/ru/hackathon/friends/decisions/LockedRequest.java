package ru.hackathon.friends.decisions;

import ru.hackathon.friends.requests.FriendRequestStatus;

/** Заявка, прочитанная с блокировкой строки до конца транзакции. */
public record LockedRequest(long id, long senderId, long recipientId, FriendRequestStatus status) {
}
