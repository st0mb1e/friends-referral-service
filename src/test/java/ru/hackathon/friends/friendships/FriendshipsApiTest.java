package ru.hackathon.friends.friendships;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.hackathon.friends.support.DatabaseTest;
import ru.hackathon.friends.support.TestApp;
import ru.hackathon.friends.support.TestDatabase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DatabaseTest
class FriendshipsApiTest {

    private TestDatabase db;
    private TestApp app;

    @BeforeEach
    void start() throws Exception {
        db = TestDatabase.create();
        db.seedDemoUsers();
        app = TestApp.start(db);
    }

    @AfterEach
    void stop() throws Exception {
        app.close();
        db.close();
    }

    @Test
    void friendsListedOnBothSides() throws Exception {
        db.execute("INSERT INTO friendships (user_low_id, user_high_id) VALUES (?, ?)", 2L, 3L);

        var user2 = app.client().get("/friends", 2).assertStatus(200);
        var user3 = app.client().get("/friends", 3).assertStatus(200);

        assertTrue(user2.body().path("items").isArray());
        assertTrue(user3.body().path("items").isArray());

        assertEquals(1, user2.body().path("items").size());
        assertEquals(3, user2.body().path("items").get(0).path("id").asLong());
        assertEquals("user3", user2.body().path("items").get(0).path("login").asText());

        assertEquals(1, user3.body().path("items").size());
        assertEquals(2, user3.body().path("items").get(0).path("id").asLong());
        assertEquals("user2", user3.body().path("items").get(0).path("login").asText());

        var repeated = app.client().get("/friends", 2).assertStatus(200);
        assertEquals(user2.body(), repeated.body());
    }

    @Test
    void listIsOrderedAndOwn() throws Exception {
        db.execute("INSERT INTO friendships (user_low_id, user_high_id) VALUES (?, ?)", 1L, 4L);
        db.execute("INSERT INTO friendships (user_low_id, user_high_id) VALUES (?, ?)", 1L, 2L);
        db.execute("INSERT INTO friendships (user_low_id, user_high_id) VALUES (?, ?)", 3L, 5L);

        var user1 = app.client().get("/friends", 1).assertStatus(200);
        var user3 = app.client().get("/friends", 3).assertStatus(200);
        var user2 = app.client().get("/friends", 2).assertStatus(200);

        assertTrue(user1.body().path("items").isArray());
        assertTrue(user3.body().path("items").isArray());
        assertTrue(user2.body().path("items").isArray());

        var user1Items = user1.body().path("items");
        assertEquals(2, user1Items.size());
        assertEquals(2, user1Items.get(0).path("id").asLong());
        assertEquals(4, user1Items.get(1).path("id").asLong());

        var user3Items = user3.body().path("items");
        assertEquals(1, user3Items.size());
        assertEquals(5, user3Items.get(0).path("id").asLong());

        var user2Items = user2.body().path("items");
        assertEquals(1, user2Items.size());
        assertEquals(1, user2Items.get(0).path("id").asLong());
    }

    @Test
    void unfriendTwiceIs204() throws Exception {
        db.execute("INSERT INTO friendships (user_low_id, user_high_id) VALUES (?, ?)", 2L, 3L);

        var firstDelete = app.client().delete("/friends/3", 2);
        firstDelete.assertStatus(204);
        assertEquals("", firstDelete.raw());

        var secondDelete = app.client().delete("/friends/3", 2);
        secondDelete.assertStatus(204);
        assertEquals("", secondDelete.raw());

        var user2 = app.client().get("/friends", 2).assertStatus(200);
        var user3 = app.client().get("/friends", 3).assertStatus(200);

        assertTrue(user2.body().path("items").isArray());
        assertTrue(user3.body().path("items").isArray());

        assertEquals(0, user2.body().path("items").size());
        assertEquals(0, user3.body().path("items").size());
        assertEquals(0, db.count("friendships"));
    }

    @Test
    void unfriendKeepsInvitationAndRequests() throws Exception {
        long user6 = db.insertUser("user6", "DEMO0006");

        db.execute("INSERT INTO referrals (invitee_id, inviter_id) VALUES (?, ?)", user6, 1L);

        db.execute("INSERT INTO friend_requests (sender_id, recipient_id, status) "
            + "VALUES (?, ?, 'accepted')", 1L, user6);

        db.execute("INSERT INTO friendships (user_low_id, user_high_id) VALUES (?, ?)", 1L, user6);

        app.client().delete("/friends/1", user6).assertStatus(204);

        assertEquals(0, db.count("friendships"));

        assertEquals(1,
            db.queryLong("SELECT count(*) FROM referrals WHERE invitee_id = ? AND inviter_id = ?",
                user6, 1L));

        assertEquals(1, db.queryLong("SELECT count(*) FROM friend_requests "
            + "WHERE sender_id = ? AND recipient_id = ? AND status = 'accepted'", 1L, user6));
    }

    @Test
    void unfriendStrangerIs204() throws Exception {
        db.execute("INSERT INTO friendships (user_low_id, user_high_id) VALUES (1, 2), (3, 4)");

        app.client().delete("/friends/5", 1).assertStatus(204);
        app.client().delete("/friends/999", 1).assertStatus(204);

        assertEquals(2, db.count("friendships"));
    }

    @Test
    void selfUnfriendIs400() {
        app.client().delete("/friends/1", 1).assertError(400, "self_friend");
    }

    @Test
    void invalidIdIs400() {
        app.client().delete("/friends/abc", 1).assertError(400, "invalid_id");
    }

    @Test
    void requiresUser() {
        app.client().get("/friends").assertError(401, "invalid_user_id");

        app.client().get("/friends", 999).assertError(401, "invalid_user_id");
    }
}
