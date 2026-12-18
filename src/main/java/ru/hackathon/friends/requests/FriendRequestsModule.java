package ru.hackathon.friends.requests;

import ru.hackathon.friends.db.Sql;
import ru.hackathon.friends.db.Transactions;
import ru.hackathon.friends.db.UserLookup;
import ru.hackathon.friends.friendships.Friendships;
import ru.hackathon.friends.http.ApiException;
import ru.hackathon.friends.http.Items;
import ru.hackathon.friends.http.Request;
import ru.hackathon.friends.http.Response;
import ru.hackathon.friends.http.Router;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.OptionalLong;

/** Регистрирует маршруты отправки и просмотра заявок в друзья. */
public final class FriendRequestsModule {
    static final int MAX_ATTEMPTS = 3;

    private final Transactions transactions;

    private FriendRequestsModule(Transactions transactions) {
        this.transactions = transactions;
    }

    /** Подключает защищённые маршруты заявок к роутеру. */
    public static void register(Router router, Transactions transactions) {
        FriendRequestsModule module = new FriendRequestsModule(transactions);
        router.protectedRoute("POST", "/friend-requests", module::create);
        router.protectedRoute("GET", "/friend-requests/incoming", module::incoming);
        router.protectedRoute("GET", "/friend-requests/outgoing", module::outgoing);
    }

    /**
     * Проверяет тело запроса и повторяет отправку в новой транзакции при конфликте открытых заявок.
     * Router формирует ответ с кодом и сообщением из ApiException.
     * При сбое БД или исчерпании попыток Router записывает причину в журнал и возвращает 500.
     */
    Response create(Request request) throws IOException, SQLException {
        CreateFriendRequest body = request.json(CreateFriendRequest.class);
        long senderId = request.userId();
        long recipientId = validRecipient(body);
        SQLException lastConflict = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                return Response.ok(transactions.run(connection -> send(connection, senderId, recipientId)));
            } catch (SQLException failure) {
                if (!Sql.isUniqueViolation(failure, FriendRequestRepository.ONE_PENDING_PER_PAIR)) {
                    throw failure;
                }
                lastConflict = failure;
            }
        }
        throw new IllegalStateException("Не удалось создать заявку после повторов", lastConflict);
    }

    /** Обработчик GET /friend-requests/incoming. */
    Response incoming(Request request) throws SQLException {
        long recipientId = request.userId();
        return Response.ok(new Items<>(transactions.run(
                connection -> FriendRequestRepository.listIncoming(connection, recipientId))));
    }

    /** Обработчик GET /friend-requests/outgoing. */
    Response outgoing(Request request) throws SQLException {
        long senderId = request.userId();
        return Response.ok(new Items<>(transactions.run(
                connection -> FriendRequestRepository.listOutgoing(connection, senderId))));
    }

    /** recipientId из тела или ApiException 400 invalid_recipient. */
    static long validRecipient(CreateFriendRequest body) {
        Long recipientId = body.recipientId();
        if (recipientId == null || recipientId <= 0) {
            throw new ApiException(400, "invalid_recipient", "Укажите положительный recipientId");
        }
        return recipientId;
    }

    /**
     * Проверяет условия отправки в порядке из ТЗ и возвращает созданную или найденную открытую заявку.
     * При ApiException класс Transactions откатывает транзакцию до формирования ответа.
     */
    static FriendRequestResponse send(Connection connection, long senderId, long recipientId) throws SQLException {
        if (recipientId == senderId) {
            throw new ApiException(400, "self_request", "Нельзя отправить заявку самому себе");
        }
        if (!UserLookup.exists(connection, recipientId)) {
            throw new ApiException(404, "recipient_not_found", "Получатель не найден");
        }
        checkNotFriends(connection, senderId, recipientId);
        OptionalLong existingId = FriendRequestRepository.findPendingId(connection, senderId, recipientId);
        if (existingId.isPresent()) {
            return FriendRequestResponse.of(existingId.getAsLong(), FriendRequestStatus.PENDING);
        }
        if (FriendRequestRepository.findPendingId(connection, recipientId, senderId).isPresent()) {
            throw new ApiException(409, "counter_request_pending",
                    "Этот пользователь уже отправил вам заявку: примите или отклоните её");
        }
        long id = FriendRequestRepository.insert(connection, senderId, recipientId);
        // За время отправки получатель мог принять прежнюю заявку.
        // В READ COMMITTED новый запрос увидит дружбу, а исключение откатит вставку.
        checkNotFriends(connection, senderId, recipientId);
        return FriendRequestResponse.of(id, FriendRequestStatus.PENDING);
    }

    private static void checkNotFriends(Connection connection, long senderId, long recipientId) throws SQLException {
        if (Friendships.exists(connection, senderId, recipientId)) {
            throw new ApiException(409, "already_friends", "Вы уже друзья");
        }
    }
}
