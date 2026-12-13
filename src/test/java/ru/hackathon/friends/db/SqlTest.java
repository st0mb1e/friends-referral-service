package ru.hackathon.friends.db;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.hackathon.friends.support.DatabaseTest;
import ru.hackathon.friends.support.TestDatabase;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DatabaseTest
class SqlTest {
    private TestDatabase db;

    @BeforeEach
    void start() throws Exception {
        db = TestDatabase.create();
        db.insertUser("taken", "DEMO0001");
    }

    @AfterEach
    void stop() throws Exception {
        db.close();
    }

    @Test
    void recognisesTheViolatedConstraintByName() {
        SQLException login = assertThrows(SQLException.class, () -> db.insertUser("taken", "DEMO0002"));
        assertTrue(Sql.isUniqueViolation(login, "users_unique_login"));
        assertFalse(Sql.isUniqueViolation(login, "users_unique_referral_code"));

        SQLException code = assertThrows(SQLException.class, () -> db.insertUser("other", "DEMO0001"));
        assertTrue(Sql.isUniqueViolation(code, "users_unique_referral_code"));
    }

    @Test
    void otherErrorsAreNotUniqueViolations() {
        SQLException check = assertThrows(SQLException.class, () -> db.insertUser(" ", "DEMO0003"));
        assertFalse(Sql.isUniqueViolation(check, "users_nonblank_login"));
    }
}
