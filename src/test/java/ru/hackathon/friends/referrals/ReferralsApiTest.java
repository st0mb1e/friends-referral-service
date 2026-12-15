package ru.hackathon.friends.referrals;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.hackathon.friends.support.ApiClient;
import ru.hackathon.friends.support.DatabaseTest;
import ru.hackathon.friends.support.TestApp;
import ru.hackathon.friends.support.TestDatabase;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DatabaseTest
class ReferralsApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();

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
    void listsInviteesWithCount() throws Exception {
        long user6 = db.insertUser("user6", "AAAA0006");
        long user7 = db.insertUser("user7", "AAAA0007");
        invite(user7, 1);
        invite(user6, 1);

        JsonNode body = api.get("/me/referrals", 1).assertStatus(200).body();

        assertEquals(2, body.path("count").asInt());
        assertEquals(user6, body.path("items").get(0).path("id").asLong());
        assertEquals("user6", body.path("items").get(0).path("login").asText());
        assertEquals(user7, body.path("items").get(1).path("id").asLong());
        assertEquals("user7", body.path("items").get(1).path("login").asText());
    }

    @Test
    void emptyListForUserWithoutInvitees() throws Exception {
        JsonNode body = api.get("/me/referrals", 2).assertStatus(200).body();

        assertEquals(MAPPER.readTree("{\"items\":[],\"count\":0}"), body);
    }

    @Test
    void listShowsOnlyOwnInvitees() throws Exception {
        long user6 = db.insertUser("user6", "AAAA0006");
        long user7 = db.insertUser("user7", "AAAA0007");
        invite(user6, 1);
        invite(user7, 2);

        JsonNode body = api.get("/me/referrals", 1).assertStatus(200).body();

        assertEquals(1, body.path("count").asInt());
        assertEquals(1, body.path("items").size());
        assertEquals(user6, body.path("items").get(0).path("id").asLong());
    }

    @Test
    void requiresUser() {
        api.get("/me/referrals").assertError(401, "invalid_user_id");
    }

    @Test
    void registrationByCodeCreatesLink() throws Exception {
        JsonNode body = api.post("/users", "{\"login\":\"user6\",\"referralCode\":\"DEMO0001\"}")
                .assertStatus(200).body();

        assertEquals(1, body.path("inviterId").asLong());
        assertEquals(1, db.queryLong("SELECT inviter_id FROM referrals WHERE invitee_id = ?", body.path("id").asLong()));
        assertEquals(1, api.get("/me/referrals", 1).assertStatus(200).body().path("count").asInt());
    }

    @Test
    void unknownCodeCreatesNothing() throws Exception {
        api.post("/users", "{\"login\":\"user6\",\"referralCode\":\"ZZZZ9999\"}")
                .assertError(400, "unknown_referral_code");

        assertEquals(5, db.count("users"));
        assertEquals(0, db.count("referrals"));
    }

    private void invite(long invitee, long inviter) throws Exception {
        db.execute("INSERT INTO referrals (invitee_id, inviter_id) VALUES (?, ?)", invitee, inviter);
    }
}
