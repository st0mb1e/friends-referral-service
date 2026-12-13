package ru.hackathon.friends.db;

import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;

import java.sql.SQLException;

/** Проверки ошибок PostgreSQL по коду и имени ограничения. */
public final class Sql {
    private static final String UNIQUE_VIOLATION = "23505";

    private Sql() {
    }

    /** true, если запрос нарушил уникальное ограничение или индекс с именем constraint. */
    public static boolean isUniqueViolation(SQLException failure, String constraint) {
        if (!UNIQUE_VIOLATION.equals(failure.getSQLState()) || !(failure instanceof PSQLException postgres)) {
            return false;
        }
        ServerErrorMessage message = postgres.getServerErrorMessage();
        return message != null && constraint.equals(message.getConstraint());
    }
}
