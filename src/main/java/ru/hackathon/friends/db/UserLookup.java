package ru.hackathon.friends.db;

import javax.sql.DataSource;
import java.sql.SQLException;

public final class UserLookup {
    private final DataSource database;

    public UserLookup(DataSource database) {
        this.database = database;
    }

    public boolean exists(long id) throws SQLException {
        try (var connection = database.getConnection();
             var statement = connection.prepareStatement("SELECT 1 FROM users WHERE id = ?")) {
            statement.setLong(1, id);
            try (var rows = statement.executeQuery()) {
                return rows.next();
            }
        }
    }
}
