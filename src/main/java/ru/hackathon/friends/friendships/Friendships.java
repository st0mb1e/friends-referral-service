package ru.hackathon.friends.friendships;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

/**
 * Единственный класс, который пишет в friendships. Пара хранится один раз:
 * меньший ID в user_low_id. Порядок аргументов a и b не важен. Транзакцией не управляет.
 */
public final class Friendships {
    private Friendships() {
    }

    public static boolean exists(Connection connection, long a, long b) throws SQLException {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }

    /** Повторный вызов для той же пары ничего не меняет. */
    public static void create(Connection connection, long a, long b) throws SQLException {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }

    /** Удаляет пару, если она есть. */
    public static void delete(Connection connection, long a, long b) throws SQLException {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }

    /** Друзья пользователя по возрастанию id. */
    public static List<Friend> list(Connection connection, long userId) throws SQLException {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }
}
