package ru.hackathon.friends;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.hackathon.friends.support.DatabaseTest;
import ru.hackathon.friends.support.TestApp;
import ru.hackathon.friends.support.TestDatabase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

@DatabaseTest
class PersistenceTest {
    private TestDatabase db;
    private TestApp app;

    @BeforeEach
    void start() throws Exception {
        db = TestDatabase.create();
        app = TestApp.start(db);
    }

    @AfterEach
    void stop() throws Exception {
        app.close();
        db.close();
    }

    @Test
    void dataSurvivesRestart() throws Exception {
        long id = db.insertUser("persisted", "DEMO0009");
        assertNotEquals(401, app.client().get("/friends", id).status());

        app.restart();

        assertNotEquals(401, app.client().get("/friends", id).status());
        assertEquals(1, db.count("users"));
        assertEquals(4, db.count("schema_migrations"));
    }
}
