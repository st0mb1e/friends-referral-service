package ru.hackathon.friends.users;

import ru.hackathon.friends.db.Transactions;
import ru.hackathon.friends.http.Request;
import ru.hackathon.friends.http.Response;
import ru.hackathon.friends.http.Router;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Optional;

public final class UsersModule {
    static final int MAX_LOGIN_LENGTH = 64;

    private final Transactions transactions;

    private UsersModule(Transactions transactions) {
        this.transactions = transactions;
    }

    public static void register(Router router, Transactions transactions) {
        UsersModule module = new UsersModule(transactions);
        router.publicRoute("POST", "/users", module::registerUser);
        router.protectedRoute("GET", "/me/referral-code", module::referralCode);
    }

    /** Обработчик POST /users и POST /users?ref=CODE. */
    Response registerUser(Request request) throws IOException, SQLException {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }

    /** Обработчик GET /me/referral-code. */
    Response referralCode(Request request) throws SQLException {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }

    /** Логин без изменений или ApiException 400 invalid_login. */
    static String validLogin(String login) {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }

    /**
     * Код приглашения из тела и из ?ref= после нормализации; null, если кода нет.
     * Если оба переданы и различаются, бросает ApiException 400 conflicting_referral_code.
     */
    static String chooseReferralCode(String fromBody, Optional<String> fromLink) {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }
}
