package ru.hackathon.friends.requests;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.hackathon.friends.support.ApiClient;
import ru.hackathon.friends.support.ApiResponse;
import ru.hackathon.friends.support.DatabaseTest;
import ru.hackathon.friends.support.TestApp;
import ru.hackathon.friends.support.TestDatabase;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DatabaseTest
final class FriendRequestsApiTest {
    private static final String REQUESTS = "/friend-requests";
    private static final String INCOMING = REQUESTS + "/incoming";

    private TestDatabase db;
    private TestApp app;
    private ApiClient client;

    @BeforeEach
    void start() throws Exception {
        db = TestDatabase.create();
        db.seedDemoUsers();
        app = TestApp.start(db);
        client = app.client();
    }

    @AfterEach
    void stop() throws Exception {
        try {
            if (app != null) {
                app.close();
            }
        } finally {
            if (db != null) {
                db.close();
            }
        }
    }

    @Test
    void sendCreatesPendingRequest() throws SQLException {
        ApiResponse created = send(2, 3).assertStatus(200);
        long id = created.id();

        assertTrue(id > 0);
        assertEquals("pending", created.body().path("status").asText());
        assertEquals(1, db.queryLong("""
                SELECT count(*) FROM friend_requests
                WHERE id = ? AND sender_id = 2 AND recipient_id = 3 AND status = 'pending'
                """, id));
        assertEquals(1, db.count("friend_requests"));
        assertEquals(0, db.count("friendships"));
    }

    @Test
    void repeatReturnsSameId() throws SQLException {
        long id = send(2, 3).assertStatus(200).id();

        assertEquals(id, send(2, 3).assertStatus(200).id());
        assertEquals(1, db.count("friend_requests"));
        assertEquals(1, pendingCount());
    }

    @Test
    void counterRequestIsRejected() throws SQLException {
        long id = send(2, 3).assertStatus(200).id();

        send(3, 2).assertError(409, "counter_request_pending");
        assertEquals(1, db.count("friend_requests"));
        assertEquals(id, db.queryLong("SELECT id FROM friend_requests WHERE status = 'pending'"));
    }

    @Test
    void newRequestAfterRejectIsAllowed() throws SQLException {
        long original = send(2, 3).assertStatus(200).id();
        db.execute("UPDATE friend_requests SET status = 'rejected' WHERE id = ?", original);

        ApiResponse created = send(2, 3).assertStatus(200);
        assertNotEquals(original, created.id());
        assertEquals("pending", created.body().path("status").asText());
        assertEquals(2, db.count("friend_requests"));
        assertEquals(1, pendingCount());
    }

    @Test
    void selfRequestIsRejected() throws SQLException {
        send(2, 2).assertError(400, "self_request");
        assertEquals(0, db.count("friend_requests"));
    }

    @Test
    void invalidRecipientIsRejected() throws SQLException {
        client.post(REQUESTS, "{}", 2).assertError(400, "invalid_recipient");
        client.post(REQUESTS, "{\"recipientId\":null}", 2).assertError(400, "invalid_recipient");
        client.post(REQUESTS, "{\"recipientId\":0}", 2).assertError(400, "invalid_recipient");
        client.post(REQUESTS, "{\"recipientId\":-1}", 2).assertError(400, "invalid_recipient");
        client.post(REQUESTS, "{\"recipientId\":\"abc\"}", 2).assertError(400, "invalid_json");
        client.post(REQUESTS, "{\"recipientId\":\"3\"}", 2).assertError(400, "invalid_json");
        assertEquals(0, db.count("friend_requests"));
    }

    @Test
    void unknownRecipientIsRejected() throws SQLException {
        send(2, 99).assertError(404, "recipient_not_found");
        assertEquals(0, db.count("friend_requests"));
    }

    @Test
    void friendsCannotSendRequest() throws SQLException {
        db.execute("INSERT INTO friendships (user_low_id, user_high_id) VALUES (2, 3)");

        send(3, 2).assertError(409, "already_friends");
        assertEquals(0, db.count("friend_requests"));
        assertEquals(1, db.count("friendships"));
    }

    @Test
    void incomingShowsOnlyRecipientsPending() throws SQLException {
        long id = send(2, 3).assertStatus(200).id();

        var recipientItems = client.get(INCOMING, 3).assertStatus(200).body().path("items");
        assertTrue(recipientItems.isArray());
        assertEquals(1, recipientItems.size());
        assertEquals(id, recipientItems.get(0).path("id").asLong());
        assertEquals(2, recipientItems.get(0).path("senderId").asLong());
        assertEquals("pending", recipientItems.get(0).path("status").asText());

        var senderItems = client.get(INCOMING, 2).assertStatus(200).body().path("items");
        assertTrue(senderItems.isArray());
        assertTrue(senderItems.isEmpty());
        assertEquals(1, pendingCount());
    }

    @Test
    void incomingHidesClosedRequests() throws SQLException {
        long id = send(2, 3).assertStatus(200).id();
        db.execute("UPDATE friend_requests SET status = 'accepted' WHERE id = ?", id);

        var items = client.get(INCOMING, 3).assertStatus(200).body().path("items");
        assertTrue(items.isArray());
        assertTrue(items.isEmpty());
        assertEquals("accepted", db.queryString("SELECT status FROM friend_requests WHERE id = ?", id));
    }

    @Test
    void requiresUser() throws SQLException {
        client.post(REQUESTS, "{\"recipientId\":3}").assertError(401, "invalid_user_id");
        client.get(INCOMING).assertError(401, "invalid_user_id");

        assertEquals(0, db.count("friend_requests"));
    }

    private ApiResponse send(long sender, long recipient) {
        return client.post(REQUESTS, "{\"recipientId\":" + recipient + "}", sender);
    }

    private long pendingCount() throws SQLException {
        return db.queryLong("SELECT count(*) FROM friend_requests WHERE status = 'pending'");
    }
}
