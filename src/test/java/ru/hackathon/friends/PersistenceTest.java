package ru.hackathon.friends;

import org.junit.jupiter.api.Test;
import ru.hackathon.friends.db.UserLookup;
import ru.hackathon.friends.support.DatabaseTest;
import ru.hackathon.friends.support.TestApp;
import ru.hackathon.friends.support.TestDatabase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DatabaseTest
class PersistenceTest {
    @Test
    void dataSurvivesRestart() throws Exception {
        try (var db = TestDatabase.create(); var app = TestApp.start(db)) {
            var api = app.client();
            api.get("/health").assertStatus(200);
            long id = db.insertUser("persisted", "DEMO0009");
            long migrations = db.count("schema_migrations");
            assertEquals(5, migrations);

            app.restart();

            api.get("/health").assertStatus(200);
            boolean exists = db.transactions().run(connection -> UserLookup.exists(connection, id));
            assertTrue(exists);
            assertEquals("DEMO0009", db.queryString(
                    "SELECT referral_code FROM users WHERE id = ? AND login = ?", id, "persisted"));
            assertEquals(1, db.count("users"));
            assertEquals(migrations, db.count("schema_migrations"));
        }
    }
}
