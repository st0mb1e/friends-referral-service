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

@DatabaseTest
class DecisionsApiTest {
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
    void acceptCreatesFriendship() throws Exception {
        long id = request(SENDER, RECIPIENT);

        assertDecision(decide(id, "accept", RECIPIENT), id, "accepted");

        assertEquals("accepted", status(id));
        assertEquals(1, db.queryLong("SELECT count(*) FROM friendships WHERE user_low_id = 2 AND user_high_id = 3"));
        assertEquals(1, db.count("friendships"));
    }

    @Test
    void rejectLeavesNoFriends() throws Exception {
        long id = request(SENDER, RECIPIENT);

        assertDecision(decide(id, "reject", RECIPIENT), id, "rejected");

        assertEquals("rejected", status(id));
        assertEquals(0, db.count("friendships"));
    }

    @Test
    void strangerGets403() throws Exception {
        long id = request(SENDER, RECIPIENT);

        decide(id, "accept", STRANGER).assertError(403, "not_request_recipient");

        assertEquals("pending", status(id));
        assertEquals(0, db.count("friendships"));
    }

    @Test
    void senderCannotDecideOwnRequest() throws Exception {
        long id = request(SENDER, RECIPIENT);

        decide(id, "accept", SENDER).assertError(403, "not_request_recipient");
        decide(id, "reject", SENDER).assertError(403, "not_request_recipient");
        decide(id, "reject", STRANGER).assertError(403, "not_request_recipient");

        assertEquals("pending", status(id));
        assertEquals(0, db.count("friendships"));
    }

    @Test
    void repeatAcceptKeepsOneFriendship() throws Exception {
        long id = request(SENDER, RECIPIENT);

        assertDecision(decide(id, "accept", RECIPIENT), id, "accepted");
        assertDecision(decide(id, "accept", RECIPIENT), id, "accepted");

        assertEquals(1, db.count("friendships"));
    }

    @Test
    void acceptAfterUnfriendDoesNotRestore() throws Exception {
        long id = request(SENDER, RECIPIENT);
        decide(id, "accept", RECIPIENT).assertStatus(200);
        api.delete("/friends/" + SENDER, RECIPIENT).assertStatus(204);

        assertDecision(decide(id, "accept", RECIPIENT), id, "accepted");

        assertEquals(0, db.count("friendships"));
        assertEquals(0, api.get("/friends", SENDER).assertStatus(200).body().path("items").size());
    }

    @Test
    void decisionOnCancelledRequestIsConflict() throws Exception {
        long id = request(SENDER, RECIPIENT);
        api.post("/friend-requests/" + id + "/cancel", null, SENDER).assertStatus(200);

        decide(id, "accept", RECIPIENT).assertError(409, "decision_conflict");
        decide(id, "reject", RECIPIENT).assertError(409, "decision_conflict");

        assertEquals("cancelled", status(id));
        assertEquals(0, db.count("friendships"));
    }

    @Test
    void changingDecisionIsConflict() throws Exception {
        long rejected = request(SENDER, RECIPIENT);
        decide(rejected, "reject", RECIPIENT).assertStatus(200);
        long accepted = request(SENDER, STRANGER);
        decide(accepted, "accept", STRANGER).assertStatus(200);

        decide(rejected, "accept", RECIPIENT).assertError(409, "decision_conflict");
        decide(accepted, "reject", STRANGER).assertError(409, "decision_conflict");

        assertEquals("rejected", status(rejected));
        assertEquals("accepted", status(accepted));
        assertEquals(1, db.count("friendships"));
    }

    @Test
    void repeatRejectIsOk() throws Exception {
        long id = request(SENDER, RECIPIENT);

        assertDecision(decide(id, "reject", RECIPIENT), id, "rejected");
        assertDecision(decide(id, "reject", RECIPIENT), id, "rejected");

        assertEquals("rejected", status(id));
    }

    @Test
    void unknownRequestIs404() {
        for (String action : new String[] {"accept", "reject", "cancel"}) {
            api.post("/friend-requests/999/" + action, null, RECIPIENT).assertError(404, "request_not_found");
        }
    }

    @Test
    void invalidIdIs400() {
        for (String id : new String[] {"abc", "0", "-1", "99999999999999999999"}) {
            api.post("/friend-requests/" + id + "/accept", null, RECIPIENT).assertError(400, "invalid_id");
        }
    }

    private long request(long sender, long recipient) throws Exception {
        return db.queryLong("INSERT INTO friend_requests (sender_id, recipient_id) VALUES (?, ?) RETURNING id",
                sender, recipient);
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
