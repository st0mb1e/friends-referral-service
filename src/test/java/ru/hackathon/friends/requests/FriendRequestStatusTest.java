package ru.hackathon.friends.requests;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FriendRequestStatusTest {
    @Test
    void everyStatusRoundTripsThroughItsDatabaseValue() {
        for (FriendRequestStatus status : FriendRequestStatus.values()) {
            assertEquals(status, FriendRequestStatus.fromDb(status.db()));
        }
    }

    @Test
    void unknownValueIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> FriendRequestStatus.fromDb("archived"));
    }
}
