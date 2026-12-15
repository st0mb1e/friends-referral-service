package ru.hackathon.friends.decisions;

import ru.hackathon.friends.requests.FriendRequestStatus;

/** Действие над заявкой и статус, в который оно её переводит. */
public enum Decision {
    ACCEPT(FriendRequestStatus.ACCEPTED),
    REJECT(FriendRequestStatus.REJECTED),
    CANCEL(FriendRequestStatus.CANCELLED);

    private final FriendRequestStatus target;

    Decision(FriendRequestStatus target) {
        this.target = target;
    }

    public FriendRequestStatus target() {
        return target;
    }
}
