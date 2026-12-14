package ru.hackathon.friends.requests;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;

/** Вставка и чтение заявок. Статус меняет только пакет decisions. */
public final class FriendRequestRepository {
    public static final String ONE_PENDING_PER_PAIR = "friend_requests_one_pending_per_pair";

    private FriendRequestRepository() {
    }

    /** ID открытой заявки ровно в этом направлении. */
    public static OptionalLong findPendingId(Connection connection, long senderId, long recipientId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT id FROM friend_requests
                WHERE sender_id = ? AND recipient_id = ? AND status = 'pending'
                """)) {
            statement.setLong(1, senderId);
            statement.setLong(2, recipientId);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next() ? OptionalLong.of(rows.getLong("id")) : OptionalLong.empty();
            }
        }
    }

    /** Новая заявка pending; возвращает её ID. */
    public static long insert(Connection connection, long senderId, long recipientId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO friend_requests (sender_id, recipient_id) VALUES (?, ?) RETURNING id
                """)) {
            statement.setLong(1, senderId);
            statement.setLong(2, recipientId);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) {
                    throw new SQLException("База данных не вернула ID заявки");
                }
                return rows.getLong("id");
            }
        }
    }

    /** Открытые заявки, где пользователь получатель, по возрастанию id. */
    public static List<IncomingRequest> listIncoming(Connection connection, long recipientId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT id, sender_id, status FROM friend_requests
                WHERE recipient_id = ? AND status = 'pending'
                ORDER BY id
                """)) {
            statement.setLong(1, recipientId);
            try (ResultSet rows = statement.executeQuery()) {
                List<IncomingRequest> requests = new ArrayList<>();
                while (rows.next()) {
                    requests.add(new IncomingRequest(rows.getLong("id"), rows.getLong("sender_id"),
                            rows.getString("status")));
                }
                return requests;
            }
        }
    }

    /** Заявки пользователя во всех статусах по возрастанию id. */
    public static List<OutgoingRequest> listOutgoing(Connection connection, long senderId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT id, recipient_id, status FROM friend_requests
                WHERE sender_id = ?
                ORDER BY id
                """)) {
            statement.setLong(1, senderId);
            try (ResultSet rows = statement.executeQuery()) {
                List<OutgoingRequest> requests = new ArrayList<>();
                while (rows.next()) {
                    requests.add(new OutgoingRequest(rows.getLong("id"), rows.getLong("recipient_id"),
                            rows.getString("status")));
                }
                return requests;
            }
        }
    }
}
