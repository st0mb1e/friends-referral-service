package ru.hackathon.friends.decisions;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import ru.hackathon.friends.http.ApiException;
import ru.hackathon.friends.requests.FriendRequestStatus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DecisionRulesTest {
    private static final long SENDER = 2;
    private static final long RECIPIENT = 3;
    private static final long STRANGER = 4;

    /** Каждая пара статуса заявки и действия для того, кому действие разрешено. */
    @ParameterizedTest(name = "{0} + {1} -> {2}")
    @CsvSource({
            "PENDING,   ACCEPT, ACCEPTED,  true",
            "PENDING,   REJECT, REJECTED,  true",
            "PENDING,   CANCEL, CANCELLED, true",
            "ACCEPTED,  ACCEPT, ACCEPTED,  false",
            "ACCEPTED,  REJECT, CONFLICT,  false",
            "ACCEPTED,  CANCEL, CONFLICT,  false",
            "REJECTED,  ACCEPT, CONFLICT,  false",
            "REJECTED,  REJECT, REJECTED,  false",
            "REJECTED,  CANCEL, CONFLICT,  false",
            "CANCELLED, ACCEPT, CONFLICT,  false",
            "CANCELLED, REJECT, CONFLICT,  false",
            "CANCELLED, CANCEL, CANCELLED, false"
    })
    void transitionTable(FriendRequestStatus status, Decision decision, String expected, boolean changed) {
        LockedRequest request = request(status);
        long actor = decision == Decision.CANCEL ? SENDER : RECIPIENT;

        if (expected.equals("CONFLICT")) {
            assertError(409, "decision_conflict", () -> DecisionRules.apply(request, actor, decision));
        } else {
            Outcome outcome = DecisionRules.apply(request, actor, decision);
            assertEquals(new Outcome(FriendRequestStatus.valueOf(expected), changed), outcome);
        }
    }

    @ParameterizedTest
    @EnumSource(Decision.class)
    void strangerCannotDecide(Decision decision) {
        String code = decision == Decision.CANCEL ? "not_request_sender" : "not_request_recipient";

        assertError(403, code, () -> DecisionRules.apply(request(FriendRequestStatus.PENDING), STRANGER, decision));
    }

    @Test
    void senderCannotAccept() {
        assertError(403, "not_request_recipient",
                () -> DecisionRules.apply(request(FriendRequestStatus.PENDING), SENDER, Decision.ACCEPT));
    }

    @Test
    void recipientCannotCancel() {
        assertError(403, "not_request_sender",
                () -> DecisionRules.apply(request(FriendRequestStatus.PENDING), RECIPIENT, Decision.CANCEL));
    }

    private static LockedRequest request(FriendRequestStatus status) {
        return new LockedRequest(1, SENDER, RECIPIENT, status);
    }

    private static void assertError(int status, String code, Runnable action) {
        ApiException failure = assertThrows(ApiException.class, action::run);
        assertEquals(status, failure.status());
        assertEquals(code, failure.code());
    }
}
