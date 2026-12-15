package ru.hackathon.friends.friendships;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Единственный класс, который пишет в friendships. Пара хранится один раз: меньший ID в
 * user_low_id. Порядок аргументов a и b не важен. Транзакцией не управляет.
 */
public final class Friendships {

    private Friendships() {
    }

    /**
     * Проверяет наличие дружбы между двумя пользователями.
     *
     * @return true, если дружба существует
     * @throws SQLException при ошибке обращения к базе данных
     */
    public static boolean exists(Connection connection, long a, long b) throws SQLException {
        long low = Math.min(a, b);
        long high = Math.max(a, b);

        String sql = """
            SELECT 1 FROM friendships
            WHERE user_low_id = ? AND user_high_id = ?
            """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, low);
            statement.setLong(2, high);

            try (ResultSet result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    /**
     * Создаёт дружбу между двумя пользователями. Повторный вызов для той же пары не меняет данные.
     *
     * @throws SQLException при ошибке обращения к базе данных
     */
    public static void create(Connection connection, long a, long b) throws SQLException {
        long low = Math.min(a, b);
        long high = Math.max(a, b);

        String sql = """
            INSERT INTO friendships (user_low_id, user_high_id)
            VALUES (?, ?)
            ON CONFLICT DO NOTHING
            """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, low);
            statement.setLong(2, high);
            statement.executeUpdate();
        }
    }

    /**
     * Удаляет дружбу между двумя пользователями, если она существует.
     *
     * @throws SQLException при ошибке обращения к базе данных
     */
    public static void delete(Connection connection, long a, long b) throws SQLException {
        long low = Math.min(a, b);
        long high = Math.max(a, b);

        String sql = """
            DELETE FROM friendships
            WHERE user_low_id = ? AND user_high_id = ?
            """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, low);
            statement.setLong(2, high);
            statement.executeUpdate();
        }
    }

    /**
     * Возвращает список друзей пользователя по возрастанию ID.
     *
     * @return список друзей
     * @throws SQLException при ошибке обращения к базе данных
     */
    public static List<Friend> list(Connection connection, long userId) throws SQLException {
        String sql = """
            SELECT u.id, u.login
            FROM friendships f
            JOIN users u ON u.id = CASE
                WHEN f.user_low_id = ? THEN f.user_high_id
                ELSE f.user_low_id
            END
            WHERE f.user_low_id = ? OR f.user_high_id = ?
            ORDER BY u.id
            """;

        List<Friend> friends = new ArrayList<>();

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            statement.setLong(2, userId);
            statement.setLong(3, userId);

            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    friends.add(new Friend(result.getLong("id"), result.getString("login")));
                }
            }
        }

        return friends;
    }
}
