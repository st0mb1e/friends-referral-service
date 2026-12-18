package ru.hackathon.friends.users;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.hackathon.friends.support.ApiResponse;
import ru.hackathon.friends.support.DatabaseTest;
import ru.hackathon.friends.support.TestApp;
import ru.hackathon.friends.support.TestDatabase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DatabaseTest
class UsersApiTest {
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
    void registersWithoutInvitation() throws Exception {
        ApiResponse response = app.client().post("/users", "{\"login\":\"user6\"}").assertStatus(200);

        long id = response.id();
        String code = response.body().path("referralCode").asText();
        assertEquals("user6", response.body().path("login").asText());
        assertTrue(response.body().path("inviterId").isNull());
        assertTrue(code.matches("[A-Z0-9]{8}"), () -> "Код: " + code);
        assertEquals(6, db.count("users"));
        assertEquals(code, db.queryString("SELECT referral_code FROM users WHERE id = ?", id));
        assertEquals(0, db.count("referrals"));
    }

    @Test
    void duplicateLoginIsRejected() throws Exception {
        app.client().post("/users", "{\"login\":\"user6\"}").assertStatus(200);

        app.client().post("/users", "{\"login\":\"user6\"}").assertError(409, "login_taken");

        assertEquals(6, db.count("users"));
    }

    @Test
    void takenLoginWinsOverUnknownCode() throws Exception {
        app.client().post("/users", "{\"login\":\"user1\",\"referralCode\":\"ZZZZ9999\"}")
                .assertError(409, "login_taken");

        assertEquals(5, db.count("users"));
    }

    @Test
    void invalidLoginIsRejected() throws Exception {
        app.client().post("/users", "{}").assertError(400, "invalid_login");
        app.client().post("/users", "{\"login\":\"\"}").assertError(400, "invalid_login");
        app.client().post("/users", "{\"login\":\"" + "a".repeat(65) + "\"}")
                .assertError(400, "invalid_login");

        assertEquals(5, db.count("users"));
    }

    @Test
    void malformedBodyIsRejected() throws Exception {
        app.client().post("/users", "{\"login\":\"a\",\"extra\":1}").assertError(400, "invalid_json");
        app.client().post("/users", "{\"login\":123}").assertError(400, "invalid_json");

        assertEquals(5, db.count("users"));
    }

    @Test
    void loginWithSpacesIsTheSameLogin() throws Exception {
        app.client().post("/users", "{\"login\":\" user1 \"}").assertError(409, "login_taken");
        ApiResponse created = app.client().post("/users", "{\"login\":\" user6 \"}").assertStatus(200);

        assertEquals("user6", created.body().path("login").asText());
        assertEquals("user6", db.queryString("SELECT login FROM users WHERE id = ?", created.id()));
        assertEquals(6, db.count("users"));
    }

    @Test
    void loginOf64CharactersIsAccepted() throws Exception {
        app.client().post("/users", "{\"login\":\"" + "a".repeat(64) + "\"}").assertStatus(200);

        assertEquals(6, db.count("users"));
    }

    @Test
    void ownNewCodeDoesNotCountAsInvitation() throws Exception {
        forceReferralCode("ZZZZ9999", "true");

        app.client().post("/users", "{\"login\":\"user6\",\"referralCode\":\"ZZZZ9999\"}")
                .assertError(400, "unknown_referral_code");

        assertEquals(5, db.count("users"));
        assertEquals(0, db.count("referrals"));
    }

    @Test
    void registrationFailsWhenEveryCodeIsTaken() throws Exception {
        forceReferralCode("DEMO0001", "nextval('forced_codes') > 0");

        app.client().post("/users", "{\"login\":\"user6\"}").assertError(500, "internal_error");

        assertEquals(UserRepository.MAX_CODE_ATTEMPTS, db.queryLong("SELECT last_value FROM forced_codes"));
        assertEquals(5, db.count("users"));
    }

    @Test
    void referralCodeIsStable() throws Exception {
        ApiResponse first = app.client().get("/me/referral-code", 1).assertStatus(200);
        ApiResponse second = app.client().get("/me/referral-code", 1).assertStatus(200);
        assertEquals("DEMO0001", first.body().path("referralCode").asText());
        assertEquals("DEMO0001", second.body().path("referralCode").asText());

        long id = app.client().post("/users", "{\"login\":\"user6\"}").assertStatus(200).id();
        String issued = app.client().get("/me/referral-code", id).assertStatus(200)
                .body().path("referralCode").asText();
        assertEquals(app.client().get("/me/referral-code", id).assertStatus(200)
                .body().path("referralCode").asText(), issued);
    }

    @Test
    void referralCodeRequiresUser() {
        app.client().get("/me/referral-code").assertError(401, "invalid_user_id");
    }

    @Test
    void conflictingCodesAreRejected() throws Exception {
        app.client().post("/users?ref=DEMO0002", "{\"login\":\"u7\",\"referralCode\":\"DEMO0001\"}")
                .assertError(400, "conflicting_referral_code");

        assertEquals(5, db.count("users"));
    }

    @Test
    void registersByCodeInBody() throws Exception {
        ApiResponse response = app.client().post("/users", "{\"login\":\"user6\",\"referralCode\":\"DEMO0001\"}")
                .assertStatus(200);

        assertEquals(1, response.body().path("inviterId").asLong());
        assertEquals(1, db.count("referrals WHERE invitee_id = " + response.id()));
        assertEquals(1, db.queryLong("SELECT inviter_id FROM referrals WHERE invitee_id = ?", response.id()));
    }

    @Test
    void retriesTakenCodeWithoutDuplicatingInvitation() throws Exception {
        // Только в схеме теста первая вставка получает занятый код U1.
        db.execute("CREATE SEQUENCE code_attempt");
        db.execute("""
                CREATE FUNCTION force_first_collision() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN
                    IF nextval('code_attempt') = 1 THEN
                        NEW.referral_code := 'DEMO0001';
                    END IF;
                    RETURN NEW;
                END $$""");
        db.execute("""
                CREATE TRIGGER collide_once BEFORE INSERT ON users
                FOR EACH ROW EXECUTE FUNCTION force_first_collision()""");

        ApiResponse response = app.client().post("/users?ref=DEMO0001", "{\"login\":\"user6\"}")
                .assertStatus(200);

        assertTrue(db.queryLong("SELECT last_value FROM code_attempt") >= 2);
        assertEquals(6, db.count("users"));
        assertEquals("DEMO0001", db.queryString("SELECT referral_code FROM users WHERE id = 1"));
        assertEquals(response.body().path("referralCode").asText(),
                db.queryString("SELECT referral_code FROM users WHERE id = ? AND login = 'user6'", response.id()));
        assertEquals(1, response.body().path("inviterId").asLong());
        assertEquals(1, db.count("referrals"));
        assertEquals(1, db.queryLong("SELECT inviter_id FROM referrals WHERE invitee_id = ?", response.id()));
    }

    @Test
    void ownCodeDoesNotAllowRegisteringAgain() throws Exception {
        app.client().post("/users", "{\"login\":\"user1\",\"referralCode\":\"DEMO0001\"}")
                .assertError(409, "login_taken");

        assertEquals(5, db.count("users"));
        assertEquals(0, db.count("referrals"));
    }

    @Test
    void registersByLinkCode() throws Exception {
        ApiResponse response = app.client().post("/users?ref=demo0001", "{\"login\":\"user7\"}")
                .assertStatus(200);

        assertEquals(1, response.body().path("inviterId").asLong());
        assertEquals(1, db.count("referrals WHERE invitee_id = " + response.id()));
    }

    @Test
    void unknownCodeCreatesNothing() throws Exception {
        app.client().post("/users", "{\"login\":\"user7\",\"referralCode\":\"ZZZZ9999\"}")
                .assertError(400, "unknown_referral_code");

        assertEquals(5, db.count("users"));
        assertEquals(0, db.count("referrals"));
    }

    /** Триггер подменяет код новой строки на {@code code}, пока условие истинно. Попытки считает forced_codes. */
    private void forceReferralCode(String code, String condition) throws Exception {
        db.execute("CREATE SEQUENCE forced_codes");
        db.execute("""
                CREATE FUNCTION force_referral_code() RETURNS trigger AS $$
                BEGIN
                    IF %s THEN
                        NEW.referral_code := '%s';
                    END IF;
                    RETURN NEW;
                END
                $$ LANGUAGE plpgsql
                """.formatted(condition, code));
        db.execute("CREATE TRIGGER force_referral_code BEFORE INSERT ON users "
                + "FOR EACH ROW EXECUTE FUNCTION force_referral_code()");
    }
}
