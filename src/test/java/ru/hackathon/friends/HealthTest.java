package ru.hackathon.friends;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.hackathon.friends.support.ApiClient;
import ru.hackathon.friends.support.DatabaseTest;
import ru.hackathon.friends.support.TestApp;
import ru.hackathon.friends.support.TestDatabase;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DatabaseTest
class HealthTest {
    private TestDatabase db;
    private TestApp app;
    private ApiClient api;

    @BeforeEach
    void start() throws Exception {
        db = TestDatabase.create();
        app = TestApp.start(db);
        api = app.client();
    }

    @AfterEach
    void stop() throws Exception {
        app.close();
        db.close();
    }

    @Test
    void healthReportsDatabaseConnection() {
        var response = api.get("/health").assertStatus(200);
        assertEquals("ok", response.body().path("status").asText());
    }

    @Test
    void protectedRoutesRejectUnknownUser() {
        api.get("/friends").assertError(401, "invalid_user_id");
        api.get("/friends", 42).assertError(401, "invalid_user_id");
    }
}
