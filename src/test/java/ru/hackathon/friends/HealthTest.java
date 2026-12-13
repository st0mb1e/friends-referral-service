package ru.hackathon.friends;

import org.junit.jupiter.api.Test;
import ru.hackathon.friends.support.DatabaseTest;
import ru.hackathon.friends.support.TestApp;
import ru.hackathon.friends.support.TestDatabase;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DatabaseTest
class HealthTest {
    @Test
    void healthReportsDatabaseConnection() throws Exception {
        try (var db = TestDatabase.create(); var app = TestApp.start(db)) {
            var response = app.client().get("/health").assertStatus(200);
            assertEquals("ok", response.body().path("status").asText());
        }
    }
}
