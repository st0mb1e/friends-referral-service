package ru.hackathon.friends.requests;

import org.junit.jupiter.api.Test;
import ru.hackathon.friends.support.DatabaseTest;
import ru.hackathon.friends.support.TestApp;
import ru.hackathon.friends.support.TestDatabase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DatabaseTest
final class OutgoingRequestsApiTest {
    private static final String REQUESTS = "/friend-requests";
    private static final String OUTGOING = REQUESTS + "/outgoing";

    @Test
    void listsAllStatusesInOrder() throws Exception {
        try (var db = TestDatabase.create(); var app = TestApp.start(db)) {
            db.seedDemoUsers();
            var client = app.client();
            long first = client.post(REQUESTS, "{\"recipientId\":3}", 2).assertStatus(200).id();
            long second = client.post(REQUESTS, "{\"recipientId\":4}", 2).assertStatus(200).id();
            db.execute("UPDATE friend_requests SET status = 'rejected' WHERE id = ?", second);

            var items = client.get(OUTGOING, 2).assertStatus(200).body().path("items");
            assertTrue(items.isArray());
            assertEquals(2, items.size());
            assertEquals(first, items.get(0).path("id").asLong());
            assertEquals(3, items.get(0).path("recipientId").asLong());
            assertEquals("pending", items.get(0).path("status").asText());
            assertEquals(second, items.get(1).path("id").asLong());
            assertEquals(4, items.get(1).path("recipientId").asLong());
            assertEquals("rejected", items.get(1).path("status").asText());
        }
    }

    @Test
    void showsOnlyOwnRequests() throws Exception {
        try (var db = TestDatabase.create(); var app = TestApp.start(db)) {
            db.seedDemoUsers();
            var client = app.client();
            long own = client.post(REQUESTS, "{\"recipientId\":4}", 2).assertStatus(200).id();
            client.post(REQUESTS, "{\"recipientId\":2}", 3).assertStatus(200);

            var items = client.get(OUTGOING, 2).assertStatus(200).body().path("items");
            assertTrue(items.isArray());
            assertEquals(1, items.size());
            assertEquals(own, items.get(0).path("id").asLong());
        }
    }

    @Test
    void emptyForNewUser() throws Exception {
        try (var db = TestDatabase.create(); var app = TestApp.start(db)) {
            db.seedDemoUsers();
            var items = app.client().get(OUTGOING, 5).assertStatus(200).body().path("items");

            assertTrue(items.isArray());
            assertTrue(items.isEmpty());
        }
    }
}
