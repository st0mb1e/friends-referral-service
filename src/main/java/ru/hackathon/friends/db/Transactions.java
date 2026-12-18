package ru.hackathon.friends.db;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;

/** Выполняет работу в одной транзакции и откатывает её при любом исключении. */
public final class Transactions {
    private final DataSource database;

    public Transactions(DataSource database) {
        this.database = database;
    }

    /**
     * Открывает соединение, выполняет {@code work} и фиксирует транзакцию.
     * Исключение из {@code work} пробрасывается дальше после отката.
     */
    public <T> T run(Work<T> work) throws SQLException {
        try (Connection connection = database.getConnection()) {
            connection.setAutoCommit(false);
            try {
                T result = work.execute(connection);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException | Error failure) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
                throw failure;
            }
        }
    }

    /** Работа внутри транзакции. Все запросы идут через переданное соединение. */
    @FunctionalInterface
    public interface Work<T> {
        T execute(Connection connection) throws SQLException;
    }
}
