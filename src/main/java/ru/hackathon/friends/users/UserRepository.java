package ru.hackathon.friends.users;

import java.sql.Connection;
import java.sql.SQLException;

/** Единственный класс, который пишет в таблицу users. */
public final class UserRepository {
    static final int MAX_CODE_ATTEMPTS = 5;

    private UserRepository() {
    }

    /**
     * Вставляет пользователя с новым кодом. При коллизии кода пробует другой код,
     * не больше MAX_CODE_ATTEMPTS раз. Занятый логин даёт ApiException 409 login_taken.
     */
    public static NewUser insert(Connection connection, String login) throws SQLException {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }

    /** Код существующего пользователя. */
    public static String findReferralCode(Connection connection, long userId) throws SQLException {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }
}
