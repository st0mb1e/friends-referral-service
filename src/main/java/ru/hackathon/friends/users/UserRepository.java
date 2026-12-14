package ru.hackathon.friends.users;

import ru.hackathon.friends.db.Sql;
import ru.hackathon.friends.http.ApiException;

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
     *
     * @return ID, логин и код вставленного пользователя
     * @throws ApiException 409 login_taken, если логин уже занят
     */
    public static NewUser insert(Connection connection, String login) throws SQLException {
        for (int attempt = 0; attempt < MAX_CODE_ATTEMPTS; attempt++) {
            String code = ReferralCodes.generate();
            try (var statement = connection.prepareStatement(
                    "INSERT INTO users (login, referral_code) VALUES (?, ?) "
                            + "ON CONFLICT ON CONSTRAINT users_unique_referral_code DO NOTHING RETURNING id")) {
                statement.setString(1, login);
                statement.setString(2, code);
                try (var rows = statement.executeQuery()) {
                    if (rows.next()) {
                        return new NewUser(rows.getLong(1), login, code);
                    }
                }
            } catch (SQLException failure) {
                if (Sql.isUniqueViolation(failure, "users_unique_login")) {
                    throw new ApiException(409, "login_taken", "Логин уже занят");
                }
                throw failure;
            }
        }
        throw new IllegalStateException("Не удалось подобрать свободный код приглашения");
    }

    /**
     * Код существующего пользователя.
     *
     * @throws IllegalStateException если пользователя с таким ID нет
     */
    public static String findReferralCode(Connection connection, long userId) throws SQLException {
        try (var statement = connection.prepareStatement("SELECT referral_code FROM users WHERE id = ?")) {
            statement.setLong(1, userId);
            try (var rows = statement.executeQuery()) {
                if (!rows.next()) {
                    throw new IllegalStateException("Пользователь не найден: " + userId);
                }
                return rows.getString(1);
            }
        }
    }
}
