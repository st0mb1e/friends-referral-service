package ru.hackathon.friends.requests;

/** Ответ на отправку заявки и на решение по ней: {"id":10,"status":"pending"}. */
public record FriendRequestResponse(long id, String status) {
    public static FriendRequestResponse of(long id, FriendRequestStatus status) {
        return new FriendRequestResponse(id, status.db());
    }
}
