package ru.hackathon.friends.decisions;

import ru.hackathon.friends.db.Transactions;
import ru.hackathon.friends.http.Request;
import ru.hackathon.friends.http.Response;
import ru.hackathon.friends.http.Router;
import ru.hackathon.friends.requests.FriendRequestResponse;

import java.sql.Connection;
import java.sql.SQLException;

public final class DecisionsModule {
    private final Transactions transactions;

    private DecisionsModule(Transactions transactions) {
        this.transactions = transactions;
    }

    public static void register(Router router, Transactions transactions) {
        DecisionsModule module = new DecisionsModule(transactions);
        router.protectedRoute("POST", "/friend-requests/{requestId}/accept", request -> module.handle(request, Decision.ACCEPT));
        router.protectedRoute("POST", "/friend-requests/{requestId}/reject", request -> module.handle(request, Decision.REJECT));
        router.protectedRoute("POST", "/friend-requests/{requestId}/cancel", request -> module.handle(request, Decision.CANCEL));
    }

    /** Общий обработчик трёх маршрутов: ID из пути, decide в одной транзакции. */
    Response handle(Request request, Decision decision) throws SQLException {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }

    /** Блокировка, правила, запись статуса и, при новом принятии, дружба. */
    static FriendRequestResponse decide(Connection connection, long requestId, long userId, Decision decision) throws SQLException {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }
}
