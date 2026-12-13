package ru.hackathon.friends.friendships;

import ru.hackathon.friends.db.Transactions;
import ru.hackathon.friends.http.Request;
import ru.hackathon.friends.http.Response;
import ru.hackathon.friends.http.Router;

import java.sql.SQLException;

public final class FriendshipsModule {
    private final Transactions transactions;

    private FriendshipsModule(Transactions transactions) {
        this.transactions = transactions;
    }

    public static void register(Router router, Transactions transactions) {
        FriendshipsModule module = new FriendshipsModule(transactions);
        router.protectedRoute("GET", "/friends", module::friends);
        router.protectedRoute("DELETE", "/friends/{friendId}", module::unfriend);
    }

    /** Обработчик GET /friends. */
    Response friends(Request request) throws SQLException {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }

    /** Обработчик DELETE /friends/{friendId}. */
    Response unfriend(Request request) throws SQLException {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }
}
