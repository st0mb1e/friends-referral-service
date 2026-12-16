package ru.hackathon.friends.decisions;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.hackathon.friends.support.ApiClient;
import ru.hackathon.friends.support.ApiResponse;
import ru.hackathon.friends.support.DatabaseTest;
import ru.hackathon.friends.support.TestApp;
import ru.hackathon.friends.support.TestDatabase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

@DatabaseTest
class CancelApiTest {
    private static final long SENDER = 2;
    private static final long RECIPIENT = 3;
    private static final long STRANGER = 4;

    private TestDatabase db;
    private TestApp app;
    private ApiClient api;

    @BeforeEach
    void start() throws Exception {
        db = TestDatabase.create();
        db.seedDemoUsers();
        app = TestApp.start(db);
        api = app.client();
    }

    @AfterEach
    void stop() throws Exception {
        app.close();
        db.close();
    }

    @Test
    void senderCancelsPending() throws Exception {
        long id = request();

        assertDecision(decide(id, "cancel", SENDER), id, "cancelled");

        assertEquals("cancelled", status(id));
        ApiResponse incoming = api.get("/friend-requests/incoming", RECIPIENT).assertStatus(200);
        assertEquals(0, incoming.body().path("items").size());
    }

    @Test
    void cancelTwiceIsOk() throws Exception {
        long id = request();

        assertDecision(decide(id, "cancel", SENDER), id, "cancelled");
        assertDecision(decide(id, "cancel", SENDER), id, "cancelled");

        assertEquals("cancelled", status(id));
    }

    @Test
    void otherUserCannotCancel() throws Exception {
        long id = request();

        decide(id, "cancel", RECIPIENT).assertError(403, "not_request_sender");
        decide(id, "cancel", STRANGER).assertError(403, "not_request_sender");

        assertEquals("pending", status(id));
    }

    @Test
    void cannotCancelDecided() throws Exception {
        long accepted = request();
        decide(accepted, "accept", RECIPIENT).assertStatus(200);
        db.execute("DELETE FROM friendships");
        long rejected = request();
        decide(rejected, "reject", RECIPIENT).assertStatus(200);

        decide(accepted, "cancel", SENDER).assertError(409, "decision_conflict");
        decide(rejected, "cancel", SENDER).assertError(409, "decision_conflict");

        assertEquals("accepted", status(accepted));
        assertEquals("rejected", status(rejected));
    }

    @Test
    void cannotAcceptCancelled() throws Exception {
        long id = request();
        decide(id, "cancel", SENDER).assertStatus(200);

        decide(id, "accept", RECIPIENT).assertError(409, "decision_conflict");

        assertEquals("cancelled", status(id));
        assertEquals(0, db.count("friendships"));
    }

    @Test
    void newRequestAfterCancel() throws Exception {
        long cancelled = request();
        decide(cancelled, "cancel", SENDER).assertStatus(200);

        ApiResponse created = api.post("/friend-requests", "{\"recipientId\":" + RECIPIENT + "}", SENDER)
                .assertStatus(200);

        assertNotEquals(cancelled, created.id());
        assertEquals("pending", created.body().path("status").asText());
        assertEquals(2, db.count("friend_requests"));
    }

    private long request() throws Exception {
        return db.queryLong("INSERT INTO friend_requests (sender_id, recipient_id) VALUES (?, ?) RETURNING id",
                SENDER, RECIPIENT);
    }

    private ApiResponse decide(long id, String action, long userId) {
        return api.post("/friend-requests/" + id + "/" + action, null, userId);
    }

    private String status(long id) throws Exception {
        return db.queryString("SELECT status FROM friend_requests WHERE id = ?", id);
    }

    private static void assertDecision(ApiResponse response, long id, String status) {
        response.assertStatus(200);
        assertEquals(id, response.id());
        assertEquals(status, response.body().path("status").asText());
    }
}
