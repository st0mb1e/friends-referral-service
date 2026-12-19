package ru.hackathon.friends.friendships;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.hackathon.friends.support.DatabaseTest;
import ru.hackathon.friends.support.TestDatabase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DatabaseTest
class FriendshipsTest {

    private TestDatabase db;

    @BeforeEach
    void start() throws Exception {
        db = TestDatabase.create();
        db.seedDemoUsers();
    }

    @AfterEach
    void stop() throws Exception {
        db.close();
    }

    @Test
    void createStoresOrderedPair() throws Exception {
        db.transactions().run(connection -> {
            Friendships.create(connection, 5, 2);
            return null;
        });

        assertEquals(1, db.count("friendships"));
        assertEquals(2, db.queryLong(
            "SELECT user_low_id FROM friendships"
        ));
        assertEquals(5, db.queryLong(
            "SELECT user_high_id FROM friendships"
        ));
    }

    @Test
    void createTwiceKeepsOneRow() throws Exception {
        db.transactions().run(connection -> {
            Friendships.create(connection, 2, 5);
            Friendships.create(connection, 2, 5);
            return null;
        });

        assertEquals(1, db.count("friendships"));
    }

    @Test
    void existsIgnoresArgumentOrder() throws Exception {
        db.transactions().run(connection -> {
            Friendships.create(connection, 2, 3);

            assertTrue(Friendships.exists(connection, 2, 3));
            assertTrue(Friendships.exists(connection, 3, 2));
            assertFalse(Friendships.exists(connection, 2, 4));

            return null;
        });
    }

    @Test
    void deleteRemovesPairForBoth() throws Exception {
        db.transactions().run(connection -> {
            Friendships.create(connection, 2, 3);
            Friendships.create(connection, 2, 4);
            Friendships.delete(connection, 3, 2);
            return null;
        });

        assertEquals(1, db.count("friendships"));
        assertEquals(1, db.queryLong("SELECT count(*) FROM friendships WHERE user_low_id = 2 AND user_high_id = 4"));
    }
}
