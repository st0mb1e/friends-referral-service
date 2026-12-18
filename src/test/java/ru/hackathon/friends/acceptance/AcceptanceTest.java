package ru.hackathon.friends.acceptance;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.hackathon.friends.support.ApiClient;
import ru.hackathon.friends.support.ApiResponse;
import ru.hackathon.friends.support.DatabaseTest;
import ru.hackathon.friends.support.TestApp;
import ru.hackathon.friends.support.TestDatabase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Acceptance-тесты обязательных пользовательских сценариев ТЗ. Подготовка состояния выполняется
 * только через HTTP. SQL используется исключительно для проверки состояния PostgreSQL.
 */
@DatabaseTest
class AcceptanceTest {

    private static final String REFERRAL_CODE = "DEMO0001";
    private static final String FRIEND_REQUESTS = "/friend-requests";

    private TestDatabase db;
    private TestApp app;
    private ApiClient api;

    private static void assertFriendListBody(JsonNode response, long friendId, String login) {
        assertTrue(response.has("items"), "Ответ должен содержать поле items");

        JsonNode items = response.path("items");

        assertTrue(items.isArray(), "Поле items должно быть JSON-массивом");
        assertEquals(1, items.size());

        assertEquals(friendId, items.get(0).path("id").asLong());
        assertEquals(login, items.get(0).path("login").asText());
    }

    private static void assertDecision(ApiResponse response, long requestId, String status) {
        response.assertStatus(200);

        assertEquals(requestId, response.id());
        assertEquals(status, response.body().path("status").asText());
    }

    @BeforeEach
    void start() throws Exception {
        db = TestDatabase.create();
        db.seedDemoUsers();
        app = TestApp.start(db);
        api = app.client();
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
    void s01_referralCodeIsStable() {
        assertEquals(REFERRAL_CODE,
            api.get("/me/referral-code", 1).assertStatus(200).body().path("referralCode").asText());

        assertEquals(REFERRAL_CODE,
            api.get("/me/referral-code", 1).assertStatus(200).body().path("referralCode").asText());
    }

    @Test
    void s02_registrationWithValidCode() throws Exception {
        ApiResponse registration = register("user6", REFERRAL_CODE).assertStatus(200);

        long user6 = registration.id();

        assertEquals(6, user6);
        assertEquals(1, registration.body().path("inviterId").asLong());

        assertEquals(6, db.count("users"));

        assertEquals(1, db.queryLong(
            "SELECT count(*) FROM referrals " + "WHERE invitee_id = ? AND inviter_id = 1", user6));

        assertEmptyFriends(1);
        assertEmptyFriends(user6);

        JsonNode referrals = api.get("/me/referrals", 1).assertStatus(200).body();

        assertEquals(1, referrals.path("count").asInt());
        assertTrue(referrals.path("items").isArray());
        assertEquals(1, referrals.path("items").size());
    }

    @Test
    void s03_unknownCodeCreatesNothing() throws Exception {
        register("user6", "ZZZZ9999").assertError(400, "unknown_referral_code");

        assertEquals(5, db.count("users"));
        assertEquals(0, db.count("referrals"));
    }

    @Test
    void s04_sendRequest() throws Exception {
        ApiResponse response = sendRequest(2, 3).assertStatus(200);

        long requestId = response.id();

        assertTrue(requestId > 0);
        assertEquals("pending", response.body().path("status").asText());

        assertEquals(1, db.count("friend_requests"));

        assertEquals(1, db.queryLong(
            "SELECT count(*) FROM friend_requests " + "WHERE sender_id = 2 "
                + "AND recipient_id = 3 " + "AND status = 'pending'"));

        assertEquals(0, db.count("friendships"));
    }

    @Test
    void s05_incomingRequests() throws Exception {
        long requestId = sendRequest(2, 3).assertStatus(200).id();

        JsonNode incoming = api.get(FRIEND_REQUESTS + "/incoming", 3).assertStatus(200).body();

        assertTrue(incoming.has("items"));

        JsonNode items = incoming.path("items");

        assertTrue(items.isArray());
        assertEquals(1, items.size());

        assertEquals(requestId, items.get(0).path("id").asLong());
        assertEquals(2, items.get(0).path("senderId").asLong());
        assertEquals("pending", items.get(0).path("status").asText());

        JsonNode outgoingUserView = api.get(FRIEND_REQUESTS + "/incoming", 2).assertStatus(200)
            .body();

        assertTrue(outgoingUserView.has("items"));
        assertTrue(outgoingUserView.path("items").isArray());
        assertTrue(outgoingUserView.path("items").isEmpty());

        assertEquals(1, db.count("friend_requests"));
        assertEquals("pending", requestStatus(requestId));
    }

    @Test
    void s06_acceptRequest() throws Exception {
        long requestId = sendRequest(2, 3).assertStatus(200).id();

        assertDecision(decide(requestId, "accept", 3), requestId, "accepted");

        assertEquals("accepted", requestStatus(requestId));

        assertEquals(1, db.count("friendships"));

        assertEquals(1, db.queryLong(
            "SELECT count(*) FROM friendships " + "WHERE user_low_id = 2 AND user_high_id = 3"));

        assertFriendList(2, 3, "user3");
        assertFriendList(3, 2, "user2");
    }

    @Test
    void s07_rejectRequest() throws Exception {
        long rejectedId = sendRequest(2, 3).assertStatus(200).id();

        assertDecision(decide(rejectedId, "reject", 3), rejectedId, "rejected");

        ApiResponse nextRequest = sendRequest(2, 3).assertStatus(200);

        assertEquals("pending", nextRequest.body().path("status").asText());
        assertNotEquals(rejectedId, nextRequest.id());

        assertEquals("rejected", requestStatus(rejectedId));
        assertEquals("pending", requestStatus(nextRequest.id()));

        assertEquals(2, db.count("friend_requests"));
        assertEquals(0, db.count("friendships"));
    }

    @Test
    void s08_forbiddenAndCounter() throws Exception {
        long requestId = sendRequest(2, 3).assertStatus(200).id();

        decide(requestId, "accept", 4).assertError(403, "not_request_recipient");

        sendRequest(3, 2).assertError(409, "counter_request_pending");

        assertEquals("pending", requestStatus(requestId));
        assertEquals(1, db.count("friend_requests"));
        assertEquals(0, db.count("friendships"));
    }

    @Test
    void s09_friendLists() throws Exception {
        long requestId = sendRequest(2, 3).assertStatus(200).id();

        assertDecision(decide(requestId, "accept", 3), requestId, "accepted");

        JsonNode user2First = api.get("/friends", 2).assertStatus(200).body();

        JsonNode user3First = api.get("/friends", 3).assertStatus(200).body();

        JsonNode user2Second = api.get("/friends", 2).assertStatus(200).body();

        JsonNode user3Second = api.get("/friends", 3).assertStatus(200).body();

        assertEquals(user2First, user2Second);
        assertEquals(user3First, user3Second);

        assertFriendListBody(user2First, 3, "user3");
        assertFriendListBody(user3First, 2, "user2");

        assertEquals(1, db.count("friendships"));
        assertEquals("accepted", requestStatus(requestId));
    }

    @Test
    void s10_registrationWithoutCode() throws Exception {
        ApiResponse registration = register("user6", null).assertStatus(200);

        long user6 = registration.id();

        assertTrue(user6 > 0);

        assertTrue(registration.body().path("referralCode").isTextual());
        assertFalse(registration.body().path("referralCode").asText().isBlank());
        assertTrue(registration.body().path("inviterId").isNull());

        assertEquals(registration.body().path("referralCode").asText(),
            db.queryString("SELECT referral_code FROM users WHERE id = ?", user6));

        register("user6", null).assertError(409, "login_taken");

        assertEquals(6, db.count("users"));
        assertEquals(0, db.count("referrals"));

        assertEquals(0, db.queryLong("SELECT count(*) FROM referrals WHERE invitee_id = ?", user6));
    }

    @Test
    void s11_invitees() throws Exception {
        long user6 = register("user6", REFERRAL_CODE).assertStatus(200).id();

        JsonNode inviterResponse = api.get("/me/referrals", 1).assertStatus(200).body();

        assertTrue(inviterResponse.has("items"));
        assertTrue(inviterResponse.path("items").isArray());

        assertEquals(1, inviterResponse.path("count").asInt());
        assertEquals(1, inviterResponse.path("items").size());

        JsonNode invitee = inviterResponse.path("items").get(0);

        assertEquals(user6, invitee.path("id").asLong());
        assertEquals("user6", invitee.path("login").asText());

        JsonNode unrelatedResponse = api.get("/me/referrals", 2).assertStatus(200).body();

        assertTrue(unrelatedResponse.has("items"));
        assertTrue(unrelatedResponse.path("items").isArray());

        assertEquals(0, unrelatedResponse.path("count").asInt());
        assertTrue(unrelatedResponse.path("items").isEmpty());

        assertEquals(1, db.queryLong(
            "SELECT count(*) FROM referrals " + "WHERE invitee_id = ? AND inviter_id = 1", user6));
    }

    @Test
    void s12_unfriend() throws Exception {
        long user6 = register("user6", REFERRAL_CODE).assertStatus(200).id();

        long requestId = sendRequest(user6, 1).assertStatus(200).id();

        assertDecision(decide(requestId, "accept", 1), requestId, "accepted");

        ApiResponse firstDelete = api.delete("/friends/1", user6).assertStatus(204);

        assertEquals("", firstDelete.raw(), "DELETE должен возвращать пустое тело ответа");

        ApiResponse secondDelete = api.delete("/friends/1", user6).assertStatus(204);

        assertEquals("", secondDelete.raw(),
            "Повторный DELETE должен возвращать пустое тело ответа");

        assertEmptyFriends(user6);
        assertEmptyFriends(1);

        assertEquals(0, db.count("friendships"));

        assertEquals(1, db.queryLong(
            "SELECT count(*) FROM referrals " + "WHERE invitee_id = ? AND inviter_id = 1", user6));

        assertEquals("accepted", requestStatus(requestId));
    }

    @Test
    void s13_repeatsAndRestart() throws Exception {
        long firstRequestId = sendRequest(2, 3).assertStatus(200).id();

        long repeatedRequestId = sendRequest(2, 3).assertStatus(200).id();

        assertEquals(firstRequestId, repeatedRequestId);

        assertDecision(decide(firstRequestId, "accept", 3), firstRequestId, "accepted");

        assertDecision(decide(firstRequestId, "accept", 3), firstRequestId, "accepted");

        long user6 = register("user6", REFERRAL_CODE).assertStatus(200).id();

        assertEquals(1, db.count("friendships"));

        app.restart();
        api = app.client();

        assertEquals(REFERRAL_CODE,
            api.get("/me/referral-code", 1).assertStatus(200).body().path("referralCode").asText());

        JsonNode friendsResponse = api.get("/friends", 2).assertStatus(200).body();

        assertTrue(friendsResponse.has("items"));

        JsonNode friends = friendsResponse.path("items");

        assertTrue(friends.isArray());
        assertEquals(1, friends.size());
        assertEquals(3, friends.get(0).path("id").asLong());
        assertEquals("user3", friends.get(0).path("login").asText());

        JsonNode invitees = api.get("/me/referrals", 1).assertStatus(200).body();

        assertTrue(invitees.has("items"));
        assertTrue(invitees.path("items").isArray());

        assertEquals(1, invitees.path("count").asInt());
        assertEquals(1, invitees.path("items").size());
        assertEquals(user6, invitees.path("items").get(0).path("id").asLong());

        assertDecision(decide(firstRequestId, "accept", 3), firstRequestId, "accepted");

        assertEquals(1, db.count("friendships"));

        assertEquals(1, db.queryLong(
            "SELECT count(*) FROM friendships " + "WHERE user_low_id = 2 AND user_high_id = 3"));

        assertEquals("accepted", requestStatus(firstRequestId));

        assertEquals(1, db.queryLong(
            "SELECT count(*) FROM friend_requests " + "WHERE id = ? AND status = 'accepted'",
            firstRequestId));
    }

    private ApiResponse register(String login, String referralCode) {
        String referralField =
            referralCode == null ? "" : ",\"referralCode\":\"" + referralCode + "\"";

        return api.post("/users", "{\"login\":\"" + login + "\"" + referralField + "}");
    }

    private ApiResponse sendRequest(long senderId, long recipientId) {
        return api.post(FRIEND_REQUESTS, "{\"recipientId\":" + recipientId + "}", senderId);
    }

    private ApiResponse decide(long requestId, String decision, long userId) {
        return api.post(FRIEND_REQUESTS + "/" + requestId + "/" + decision, null, userId);
    }

    private String requestStatus(long requestId) throws Exception {
        return db.queryString("SELECT status FROM friend_requests WHERE id = ?", requestId);
    }

    private void assertEmptyFriends(long userId) {
        JsonNode response = api.get("/friends", userId).assertStatus(200).body();

        assertTrue(response.has("items"), "Ответ должен содержать поле items");

        JsonNode items = response.path("items");

        assertTrue(items.isArray(), "Поле items должно быть JSON-массивом");
        assertTrue(items.isEmpty(), "Список друзей должен быть пустым");
    }

    private void assertFriendList(long userId, long friendId, String login) {
        JsonNode response = api.get("/friends", userId).assertStatus(200).body();

        assertFriendListBody(response, friendId, login);
    }
}
