package ru.hackathon.friends.requests;

import ru.hackathon.friends.db.Transactions;
import ru.hackathon.friends.http.Request;
import ru.hackathon.friends.http.Response;
import ru.hackathon.friends.http.Router;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;

public final class FriendRequestsModule {
    static final int MAX_ATTEMPTS = 3;

    private final Transactions transactions;

    private FriendRequestsModule(Transactions transactions) {
        this.transactions = transactions;
    }

    public static void register(Router router, Transactions transactions) {
        FriendRequestsModule module = new FriendRequestsModule(transactions);
        router.protectedRoute("POST", "/friend-requests", module::create);
        router.protectedRoute("GET", "/friend-requests/incoming", module::incoming);
        router.protectedRoute("GET", "/friend-requests/outgoing", module::outgoing);
    }

    /** Обработчик POST /friend-requests: проверка тела, затем send в транзакции с повтором при гонке. */
    Response create(Request request) throws IOException, SQLException {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }

    /** Обработчик GET /friend-requests/incoming. */
    Response incoming(Request request) throws SQLException {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }

    /** Обработчик GET /friend-requests/outgoing. */
    Response outgoing(Request request) throws SQLException {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }

    /** recipientId из тела или ApiException 400 invalid_recipient. */
    static long validRecipient(CreateFriendRequest body) {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }

    /** Правила отправки заявки по порядку, начиная с заявки самому себе. */
    static FriendRequestResponse send(Connection connection, long senderId, long recipientId) throws SQLException {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }
}
