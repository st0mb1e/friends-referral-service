package ru.hackathon.friends.decisions;

import ru.hackathon.friends.db.Transactions;
import ru.hackathon.friends.friendships.Friendships;
import ru.hackathon.friends.http.ApiException;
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
        long requestId = request.pathId("requestId");
        long userId = request.userId();
        return Response.ok(transactions.run(connection -> decide(connection, requestId, userId, decision)));
    }

    /** Блокировка, правила, запись статуса и, при новом принятии, дружба. */
    static FriendRequestResponse decide(Connection connection, long requestId, long userId, Decision decision) throws SQLException {
        LockedRequest request = DecisionRepository.lock(connection, requestId)
                .orElseThrow(() -> new ApiException(404, "request_not_found", "Заявка не найдена"));
        Outcome outcome = DecisionRules.apply(request, userId, decision);
        if (outcome.changed()) {
            DecisionRepository.updateStatus(connection, request.id(), outcome.status());
            if (decision == Decision.ACCEPT) {
                Friendships.create(connection, request.senderId(), request.recipientId());
            }
        }
        return FriendRequestResponse.of(request.id(), outcome.status());
    }
}
