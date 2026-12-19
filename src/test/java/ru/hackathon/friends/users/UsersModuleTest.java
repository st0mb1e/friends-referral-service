package ru.hackathon.friends.users;

import org.junit.jupiter.api.Test;
import ru.hackathon.friends.http.ApiException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UsersModuleTest {
    @Test
    void loginIsStrippedOnly() {
        assertEquals("Ира", UsersModule.validLogin(" Ира "));
        assertEquals("User1", UsersModule.validLogin("User1"));
        assertEquals("a".repeat(64), UsersModule.validLogin("a".repeat(64)));
    }

    @Test
    void blankOrLongLoginIsRejected() {
        assertInvalidLogin(null);
        assertInvalidLogin("");
        assertInvalidLogin("   ");
        assertInvalidLogin("a".repeat(65));
    }

    @Test
    void codeFromBodyOrLinkIsNormalized() {
        assertEquals("DEMO0001", UsersModule.chooseReferralCode(" demo0001 ", Optional.empty()));
        assertEquals("DEMO0001", UsersModule.chooseReferralCode(null, Optional.of("demo0001")));
        assertNull(UsersModule.chooseReferralCode(null, Optional.empty()));
    }

    @Test
    void sameCodeInBodyAndLinkIsAccepted() {
        assertEquals("DEMO0001", UsersModule.chooseReferralCode("demo0001", Optional.of(" DEMO0001 ")));
    }

    @Test
    void differentCodesAreRejected() {
        ApiException failure = assertThrows(ApiException.class,
                () -> UsersModule.chooseReferralCode("DEMO0001", Optional.of("DEMO0002")));
        assertEquals(400, failure.status());
        assertEquals("conflicting_referral_code", failure.code());
    }

    private static void assertInvalidLogin(String login) {
        ApiException failure = assertThrows(ApiException.class, () -> UsersModule.validLogin(login));
        assertEquals(400, failure.status());
        assertEquals("invalid_login", failure.code());
    }
}
