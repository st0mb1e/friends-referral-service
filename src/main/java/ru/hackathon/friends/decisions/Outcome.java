package ru.hackathon.friends.decisions;

import ru.hackathon.friends.requests.FriendRequestStatus;

/** Итог решения: статус для ответа и нужно ли записывать изменение. */
public record Outcome(FriendRequestStatus status, boolean changed) {
}
