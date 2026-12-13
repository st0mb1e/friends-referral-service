package ru.hackathon.friends.requests;

/** Статусы заявки: значение db() хранится в колонке status и отдаётся в JSON. */
public enum FriendRequestStatus {
    PENDING("pending"),
    ACCEPTED("accepted"),
    REJECTED("rejected"),
    CANCELLED("cancelled");

    private final String db;

    FriendRequestStatus(String db) {
        this.db = db;
    }

    public String db() {
        return db;
    }

    public static FriendRequestStatus fromDb(String value) {
        for (FriendRequestStatus status : values()) {
            if (status.db.equals(value)) {
                return status;
            }
        }
        throw new IllegalArgumentException("Неизвестный статус заявки: " + value);
    }
}
