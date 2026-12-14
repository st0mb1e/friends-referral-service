package ru.hackathon.friends.users;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ReferralCodesTest {
    @Test
    void codesHaveEightAllowedCharacters() {
        for (int index = 0; index < 10_000; index++) {
            assertTrue(ReferralCodes.generate().matches("[A-Z0-9]{8}"));
        }
    }

    @Test
    void codesAreRandom() {
        Set<String> codes = new HashSet<>();
        for (int index = 0; index < 10_000; index++) {
            codes.add(ReferralCodes.generate());
        }
        assertTrue(codes.size() > 9_990, "Различных кодов: " + codes.size());
    }
}
