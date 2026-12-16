package ru.hackathon.friends.requests;

import org.junit.jupiter.api.Test;
import ru.hackathon.friends.support.ApiResponse;
import ru.hackathon.friends.support.DatabaseTest;
import ru.hackathon.friends.support.TestApp;
import ru.hackathon.friends.support.TestDatabase;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DatabaseTest
final class FriendRequestsConcurrencyTest {
    private static final String REQUESTS = "/friend-requests";

    @Test
    void simultaneousCounterRequestsLeaveOnePending() throws Exception {
        try (var db = TestDatabase.create(); var app = TestApp.start(db)) {
            db.seedDemoUsers();
            var client = app.client();
            List<Callable<ApiResponse>> requests = List.of(
                    () -> client.post(REQUESTS, "{\"recipientId\":3}", 2),
                    () -> client.post(REQUESTS, "{\"recipientId\":2}", 3)
            );
            for (int round = 0; round < 20; round++) {
                db.execute("DELETE FROM friend_requests");
                var responses = sendSimultaneously(requests);

                assertEquals(List.of(200, 409), responses.stream().map(ApiResponse::status).sorted().toList());
                responses.stream().filter(response -> response.status() == 409).findFirst().orElseThrow()
                        .assertError(409, "counter_request_pending");
                assertEquals(1, db.count("friend_requests"));
                assertEquals(1, db.queryLong("SELECT count(*) FROM friend_requests WHERE status = 'pending'"));
            }
        }
    }

    @Test
    void simultaneousRepeatsReturnSameId() throws Exception {
        try (var db = TestDatabase.create(); var app = TestApp.start(db)) {
            db.seedDemoUsers();
            var client = app.client();
            Callable<ApiResponse> send = () -> client.post(REQUESTS, "{\"recipientId\":3}", 2);

            var responses = sendSimultaneously(Collections.nCopies(10, send));
            long id = responses.get(0).assertStatus(200).id();
            assertTrue(id > 0);
            for (var response : responses) {
                assertEquals(id, response.assertStatus(200).id());
            }
            assertEquals(1, db.count("friend_requests"));
            assertEquals(id, db.queryLong("SELECT id FROM friend_requests WHERE status = 'pending'"));
        }
    }

    private static List<ApiResponse> sendSimultaneously(List<Callable<ApiResponse>> requests) throws Exception {
        var executor = Executors.newFixedThreadPool(requests.size());
        var ready = new CountDownLatch(requests.size());
        var start = new CountDownLatch(1);
        try {
            List<Future<ApiResponse>> futures = new ArrayList<>();
            for (var request : requests) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    return request.call();
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();

            List<ApiResponse> responses = new ArrayList<>();
            for (var future : futures) {
                responses.add(future.get(15, TimeUnit.SECONDS));
            }
            return responses;
        } finally {
            executor.shutdownNow();
        }
    }
}
