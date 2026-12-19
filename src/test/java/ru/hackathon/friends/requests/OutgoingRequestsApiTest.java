package ru.hackathon.friends.requests;

import com.fasterxml.jackson.databind.JsonNode;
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
            long pending = client.post(REQUESTS, "{\"recipientId\":3}", 2).assertStatus(200).id();
            long rejected = client.post(REQUESTS, "{\"recipientId\":4}", 2).assertStatus(200).id();
            long accepted = client.post(REQUESTS, "{\"recipientId\":5}", 2).assertStatus(200).id();
            long cancelled = client.post(REQUESTS, "{\"recipientId\":1}", 2).assertStatus(200).id();
            client.post(REQUESTS + "/" + rejected + "/reject", null, 4).assertStatus(200);
            client.post(REQUESTS + "/" + accepted + "/accept", null, 5).assertStatus(200);
            client.post(REQUESTS + "/" + cancelled + "/cancel", null, 2).assertStatus(200);

            var items = client.get(OUTGOING, 2).assertStatus(200).body().path("items");
            assertTrue(items.isArray());
            assertEquals(4, items.size());
            assertItem(items.get(0), pending, 3, "pending");
            assertItem(items.get(1), rejected, 4, "rejected");
            assertItem(items.get(2), accepted, 5, "accepted");
            assertItem(items.get(3), cancelled, 1, "cancelled");
        }
    }

    private static void assertItem(JsonNode item, long id, long recipientId, String status) {
        assertEquals(id, item.path("id").asLong());
        assertEquals(recipientId, item.path("recipientId").asLong());
        assertEquals(status, item.path("status").asText());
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
