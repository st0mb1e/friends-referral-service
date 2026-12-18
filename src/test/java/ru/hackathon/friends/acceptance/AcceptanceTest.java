package ru.hackathon.friends.acceptance;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ru.hackathon.friends.support.ApiClient;
import ru.hackathon.friends.support.ApiResponse;
import ru.hackathon.friends.support.DatabaseTest;
import ru.hackathon.friends.support.TestApp;
import ru.hackathon.friends.support.TestDatabase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Acceptance-тесты обязательных пользовательских сценариев ТЗ. Подготовка состояния выполняется
 * только через HTTP. SQL используется исключительно для проверки состояния PostgreSQL.
 */
@DatabaseTest
@DisplayName("Обязательные сценарии")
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
    @DisplayName("Сценарий 1. Повторный запрос возвращает тот же код")
    void s01_referralCodeIsStable() {
        assertEquals(REFERRAL_CODE,
            api.get("/me/referral-code", 1).assertStatus(200).body().path("referralCode").asText());

        assertEquals(REFERRAL_CODE,
            api.get("/me/referral-code", 1).assertStatus(200).body().path("referralCode").asText());
    }

    @Test
    @DisplayName("Сценарий 2. Регистрация по действительному коду")
    void s02_registrationWithValidCode() throws Exception {
        ApiResponse registration = register("user6", REFERRAL_CODE).assertStatus(200);

        long user6 = registration.id();

        assertEquals(6, user6);
        assertEquals(1, registration.body().path("inviterId").asLong());
        assertIssuedCode(registration);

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
    @DisplayName("Сценарий 3. Неизвестный код не создаёт пользователя")
    void s03_unknownCodeCreatesNothing() throws Exception {
        register("user6", "ZZZZ9999").assertError(400, "unknown_referral_code");

        assertEquals(5, db.count("users"));
        assertEquals(0, db.count("referrals"));
        assertEquals(0, api.get("/me/referrals", 1).assertStatus(200).body().path("count").asInt());
        register("user6", null).assertStatus(200);
    }

    @Test
    @DisplayName("Сценарий 4. Отправка заявки")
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
    @DisplayName("Сценарий 5. Входящие заявки видит только получатель")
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

        JsonNode senderIncoming = api.get(FRIEND_REQUESTS + "/incoming", 2).assertStatus(200)
            .body();

        assertTrue(senderIncoming.has("items"));
        assertTrue(senderIncoming.path("items").isArray());
        assertTrue(senderIncoming.path("items").isEmpty());

        assertEquals(1, db.count("friend_requests"));
        assertEquals("pending", requestStatus(requestId));
    }

    @Test
    @DisplayName("Сценарий 6. Принятие заявки")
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
    @DisplayName("Сценарий 7. Отклонение заявки")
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
        assertEmptyFriends(2);
        assertEmptyFriends(3);
    }

    @Test
    @DisplayName("Сценарий 8. Чужая заявка и встречная заявка")
    void s08_forbiddenAndCounter() throws Exception {
        long requestId = sendRequest(2, 3).assertStatus(200).id();

        decide(requestId, "accept", 4).assertError(403, "not_request_recipient");

        sendRequest(3, 2).assertError(409, "counter_request_pending");

        assertEquals("pending", requestStatus(requestId));
        assertEquals(1, db.count("friend_requests"));
        assertEquals(0, db.count("friendships"));
    }

    @Test
    @DisplayName("Сценарий 9. Списки друзей при повторном чтении")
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
    @DisplayName("Сценарий 10. Регистрация без кода и повтор логина")
    void s10_registrationWithoutCode() throws Exception {
        ApiResponse registration = register("user6", null).assertStatus(200);

        long user6 = registration.id();

        assertTrue(user6 > 0);

        assertIssuedCode(registration);
        assertTrue(registration.body().path("inviterId").isNull());

        assertEquals(registration.body().path("referralCode").asText(),
            db.queryString("SELECT referral_code FROM users WHERE id = ?", user6));

        register("user6", null).assertError(409, "login_taken");

        assertEquals(6, db.count("users"));
        assertEquals(0, db.count("referrals"));
    }

    @Test
    @DisplayName("Сценарий 11. Список приглашённых")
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
    @DisplayName("Сценарий 12. Удаление друга не трогает приглашение")
    void s12_unfriend() throws Exception {
        long user6 = register("user6", REFERRAL_CODE).assertStatus(200).id();

        long requestId = sendRequest(user6, 1).assertStatus(200).id();

        assertDecision(decide(requestId, "accept", 1), requestId, "accepted");
        assertFriendList(user6, 1, "user1");
        assertFriendList(1, user6, "user6");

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

        assertDecision(decide(requestId, "accept", 1), requestId, "accepted");
        assertEmptyFriends(user6);
        assertEquals(0, db.count("friendships"));
        assertEquals(1, api.get("/me/referrals", 1).assertStatus(200).body().path("count").asInt());
    }

    @Test
    @DisplayName("Сценарий 13. Повторы и сохранность после перезапуска")
    void s13_repeatsAndRestart() throws Exception {
        long firstRequestId = sendRequest(2, 3).assertStatus(200).id();

        long repeatedRequestId = sendRequest(2, 3).assertStatus(200).id();

        assertEquals(firstRequestId, repeatedRequestId);

        assertDecision(decide(firstRequestId, "accept", 3), firstRequestId, "accepted");

        assertDecision(decide(firstRequestId, "accept", 3), firstRequestId, "accepted");

        assertEquals(1, db.count("friend_requests"));
        assertEquals(1, db.count("friendships"));

        ApiResponse registration = register("user6", REFERRAL_CODE).assertStatus(200);
        long user6 = registration.id();
        String user6Code = registration.body().path("referralCode").asText();
        long openRequestId = sendRequest(4, 5).assertStatus(200).id();

        app.restart();

        assertEquals(REFERRAL_CODE,
            api.get("/me/referral-code", 1).assertStatus(200).body().path("referralCode").asText());
        assertEquals(user6Code,
            api.get("/me/referral-code", user6).assertStatus(200).body().path("referralCode").asText());
        register("user6", null).assertError(409, "login_taken");

        assertFriendList(2, 3, "user3");
        assertFriendList(3, 2, "user2");

        JsonNode incoming = api.get(FRIEND_REQUESTS + "/incoming", 5).assertStatus(200).body().path("items");
        assertEquals(1, incoming.size());
        assertEquals(openRequestId, incoming.get(0).path("id").asLong());
        assertEquals("pending", incoming.get(0).path("status").asText());
        JsonNode outgoing = api.get(FRIEND_REQUESTS + "/outgoing", 4).assertStatus(200).body().path("items");
        assertEquals(1, outgoing.size());
        assertEquals(openRequestId, outgoing.get(0).path("id").asLong());
        assertEquals(openRequestId, sendRequest(4, 5).assertStatus(200).id());

        JsonNode invitees = api.get("/me/referrals", 1).assertStatus(200).body();

        assertTrue(invitees.has("items"));
        assertTrue(invitees.path("items").isArray());

        assertEquals(1, invitees.path("count").asInt());
        assertEquals(1, invitees.path("items").size());
        assertEquals(user6, invitees.path("items").get(0).path("id").asLong());
        assertEquals("user6", invitees.path("items").get(0).path("login").asText());

        assertDecision(decide(firstRequestId, "accept", 3), firstRequestId, "accepted");

        assertEquals(1, db.count("friendships"));

        assertEquals(1, db.queryLong(
            "SELECT count(*) FROM friendships " + "WHERE user_low_id = 2 AND user_high_id = 3"));

        assertEquals("accepted", requestStatus(firstRequestId));

        assertEquals(2, db.count("friend_requests"));
        assertEquals(6, db.count("users"));
        assertEquals(1, db.count("referrals"));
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

    private static void assertIssuedCode(ApiResponse registration) {
        String code = registration.body().path("referralCode").asText();
        assertTrue(code.matches("[A-Z0-9]{8}"), () -> "Код не из 8 латинских заглавных букв и цифр: " + code);
        assertNotEquals(REFERRAL_CODE, code);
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
