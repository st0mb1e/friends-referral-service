package ru.hackathon.friends.db;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.hackathon.friends.support.DatabaseTest;
import ru.hackathon.friends.support.TestDatabase;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Проверяет статусы заявок и повторную отправку после отмены. */
@DatabaseTest
class CancelledStatusTest {
    private static final String INSERT_REQUEST =
            "INSERT INTO friend_requests (sender_id, recipient_id) VALUES (2, 3) RETURNING id";

    private TestDatabase db;
    private long requestId;

    @BeforeEach
    void createPendingRequest() throws SQLException {
        db = TestDatabase.create();
        db.seedDemoUsers();
        requestId = db.queryLong(INSERT_REQUEST);
    }

    @AfterEach
    void close() throws SQLException {
        db.close();
    }

    @Test
    void cancelledStatusIsAllowed() throws SQLException {
        changeStatus("cancelled");

        assertEquals("cancelled", statusOf(requestId));
    }

    @Test
    void newPendingAfterCancelledIsAllowed() throws SQLException {
        changeStatus("cancelled");
        long newId = db.queryLong(INSERT_REQUEST);

        assertEquals(2, db.count("friend_requests"));
        assertEquals("cancelled", statusOf(requestId));
        assertEquals("pending", statusOf(newId));
    }

    @Test
    void unknownStatusIsStillRejected() throws SQLException {
        SQLException error = assertThrows(SQLException.class, () -> changeStatus("archived"));

        assertEquals("23514", error.getSQLState());
        assertEquals("pending", statusOf(requestId));
    }

    private void changeStatus(String status) throws SQLException {
        db.execute("UPDATE friend_requests SET status = ? WHERE id = ?", status, requestId);
    }

    private String statusOf(long id) throws SQLException {
        return db.queryString("SELECT status FROM friend_requests WHERE id = ?", id);
    }
}
