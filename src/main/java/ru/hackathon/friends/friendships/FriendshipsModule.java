package ru.hackathon.friends.friendships;

import ru.hackathon.friends.db.Transactions;
import ru.hackathon.friends.http.ApiException;
import ru.hackathon.friends.http.Items;
import ru.hackathon.friends.http.Request;
import ru.hackathon.friends.http.Response;
import ru.hackathon.friends.http.Router;

import java.sql.SQLException;

public final class FriendshipsModule {

    private final Transactions transactions;

    private FriendshipsModule(Transactions transactions) {
        this.transactions = transactions;
    }

    /**
     * Регистрирует маршруты для работы со списком друзей.
     */
    public static void register(Router router, Transactions transactions) {
        FriendshipsModule module = new FriendshipsModule(transactions);

        router.protectedRoute("GET", "/friends", module::friends);
        router.protectedRoute("DELETE", "/friends/{friendId}", module::unfriend);
    }

    /**
     * Возвращает список друзей текущего пользователя.
     */
    Response friends(Request request) throws SQLException {
        return Response.ok(new Items<>(
            transactions.run(connection -> Friendships.list(connection, request.userId()))));
    }

    /**
     * Удаляет пользователя из списка друзей.
     */
    Response unfriend(Request request) throws SQLException {
        long userId = request.userId();
        long friendId = request.pathId("friendId");

        if (friendId == userId) {
            throw new ApiException(400, "self_friend", "Нельзя удалить из друзей самого себя");
        }

        transactions.run(connection -> {
            Friendships.delete(connection, userId, friendId);
            return null;
        });

        return Response.noContent();
    }
}