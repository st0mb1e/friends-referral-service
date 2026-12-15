package ru.hackathon.friends.decisions;

import ru.hackathon.friends.requests.FriendRequestStatus;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

/** Единственный класс, который меняет status в friend_requests. */
public final class DecisionRepository {
    private DecisionRepository() {
    }

    /** SELECT ... FOR UPDATE: строка заблокирована до конца транзакции. */
    public static Optional<LockedRequest> lock(Connection connection, long requestId) throws SQLException {
        String sql = "SELECT id, sender_id, recipient_id, status FROM friend_requests WHERE id = ? FOR UPDATE";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, requestId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    return Optional.empty();
                }
                return Optional.of(new LockedRequest(
                        result.getLong("id"),
                        result.getLong("sender_id"),
                        result.getLong("recipient_id"),
                        FriendRequestStatus.fromDb(result.getString("status"))));
            }
        }
    }

    /**
     * Записывает статус по ID без проверки текущего статуса. Вызывающий код в той же транзакции
     * сначала блокирует заявку через lock и проверяет переход через DecisionRules.apply.
     */
    public static void updateStatus(Connection connection, long requestId, FriendRequestStatus status) throws SQLException {
        String sql = "UPDATE friend_requests SET status = ? WHERE id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, status.db());
            statement.setLong(2, requestId);
            statement.executeUpdate();
        }
    }
}
