package ru.hackathon.friends.db;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;

/** Проверка, что пользователь с данным ID есть в таблице users. */
public final class UserLookup {
    private final DataSource database;

    public UserLookup(DataSource database) {
        this.database = database;
    }

    /** Проверка на отдельном соединении. Router вызывает её до транзакции обработчика. */
    public boolean exists(long id) throws SQLException {
        try (var connection = database.getConnection()) {
            return exists(connection, id);
        }
    }

    /** Проверка внутри уже открытой транзакции. */
    public static boolean exists(Connection connection, long id) throws SQLException {
        try (var statement = connection.prepareStatement("SELECT 1 FROM users WHERE id = ?")) {
            statement.setLong(1, id);
            try (var rows = statement.executeQuery()) {
                return rows.next();
            }
        }
    }
}
