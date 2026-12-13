package ru.hackathon.friends.requests;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.OptionalLong;

/** Вставка и чтение заявок. Статус меняет только пакет decisions. */
public final class FriendRequestRepository {
    public static final String ONE_PENDING_PER_PAIR = "friend_requests_one_pending_per_pair";

    private FriendRequestRepository() {
    }

    /** ID открытой заявки ровно в этом направлении. */
    public static OptionalLong findPendingId(Connection connection, long senderId, long recipientId) throws SQLException {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }

    /** Новая заявка pending; возвращает её ID. */
    public static long insert(Connection connection, long senderId, long recipientId) throws SQLException {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }

    /** Открытые заявки, где пользователь получатель, по возрастанию id. */
    public static List<IncomingRequest> listIncoming(Connection connection, long recipientId) throws SQLException {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }

    /** Заявки пользователя во всех статусах по возрастанию id. */
    public static List<OutgoingRequest> listOutgoing(Connection connection, long senderId) throws SQLException {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }
}
