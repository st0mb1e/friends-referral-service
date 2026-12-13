package ru.hackathon.friends.decisions;

import ru.hackathon.friends.requests.FriendRequestStatus;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Optional;

/** Единственный класс, который меняет status в friend_requests. */
public final class DecisionRepository {
    private DecisionRepository() {
    }

    /** SELECT ... FOR UPDATE: строка заблокирована до конца транзакции. */
    public static Optional<LockedRequest> lock(Connection connection, long requestId) throws SQLException {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }

    public static void updateStatus(Connection connection, long requestId, FriendRequestStatus status) throws SQLException {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }
}
