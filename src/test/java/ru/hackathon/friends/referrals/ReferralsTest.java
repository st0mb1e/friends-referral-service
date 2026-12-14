package ru.hackathon.friends.referrals;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.hackathon.friends.http.ApiException;
import ru.hackathon.friends.support.DatabaseTest;
import ru.hackathon.friends.support.TestDatabase;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DatabaseTest
class ReferralsTest {
    private TestDatabase db;
    private long invitee;

    @BeforeEach
    void start() throws Exception {
        db = TestDatabase.create();
        db.seedDemoUsers();
        invitee = db.insertUser("user6", "AAAA0006");
    }

    @AfterEach
    void stop() throws Exception {
        db.close();
    }

    @Test
    void attachRecordsInviter() throws Exception {
        long inviter = db.transactions().run(c -> Referrals.attach(c, invitee, " demo0001 "));

        assertEquals(1, inviter);
        assertEquals(1, db.count("referrals"));
        assertEquals(1, db.queryLong("SELECT inviter_id FROM referrals WHERE invitee_id = ?", invitee));
    }

    @Test
    void unknownCodeThrows400() throws Exception {
        assertUnknownCode("ZZZZ9999");
        assertEquals(0, db.count("referrals"));
    }

    @Test
    void emptyCodeIsUnknown() throws Exception {
        assertUnknownCode("");
        assertEquals(0, db.count("referrals"));
    }

    @Test
    void failedAttachRollsBackTheUser() throws Exception {
        assertThrows(ApiException.class, () -> db.transactions().run(c -> {
            long user7;
            try (PreparedStatement insert = c.prepareStatement(
                    "INSERT INTO users (login, referral_code) VALUES ('user7', 'AAAA0007') RETURNING id");
                 ResultSet rows = insert.executeQuery()) {
                rows.next();
                user7 = rows.getLong(1);
            }
            return Referrals.attach(c, user7, "ZZZZ9999");
        }));

        assertEquals(6, db.count("users"));
        assertEquals(0, db.count("referrals"));
    }

    @Test
    void secondInvitationOfSameUserFails() throws Exception {
        db.transactions().run(c -> Referrals.attach(c, invitee, "DEMO0001"));

        assertThrows(SQLException.class, () -> db.transactions().run(c -> Referrals.attach(c, invitee, "DEMO0002")));
        assertEquals(1, db.count("referrals"));
        assertEquals(1, db.queryLong("SELECT inviter_id FROM referrals WHERE invitee_id = ?", invitee));
    }

    private void assertUnknownCode(String code) {
        ApiException failure = assertThrows(ApiException.class,
                () -> db.transactions().run(c -> Referrals.attach(c, invitee, code)));
        assertEquals(400, failure.status());
        assertEquals("unknown_referral_code", failure.code());
        assertEquals("Код приглашения не найден", failure.getMessage());
    }
}
