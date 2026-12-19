package ru.hackathon.friends.decisions;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.hackathon.friends.support.ApiClient;
import ru.hackathon.friends.support.ApiResponse;
import ru.hackathon.friends.support.DatabaseTest;
import ru.hackathon.friends.support.TestApp;
import ru.hackathon.friends.support.TestDatabase;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Одновременные решения по одной заявке: блокировка строки оставляет одно решение и одну дружбу. */
@DatabaseTest
class DecisionsConcurrencyTest {
    private static final long SENDER = 2;
    private static final long RECIPIENT = 3;

    private TestDatabase db;
    private TestApp app;
    private ApiClient api;
    private ExecutorService pool;

    @BeforeEach
    void start() throws Exception {
        db = TestDatabase.create();
        db.seedDemoUsers();
        app = TestApp.start(db);
        api = app.client();
        pool = Executors.newFixedThreadPool(10);
    }

    @AfterEach
    void stop() throws Exception {
        pool.shutdownNow();
        app.close();
        db.close();
    }

    @Test
    void parallelAcceptsCreateOneFriendship() throws Exception {
        long id = request();
        List<Supplier<ApiResponse>> calls = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            calls.add(() -> decide(id, "accept"));
        }

        for (ApiResponse response : runTogether(calls)) {
            response.assertStatus(200);
            assertEquals("accepted", response.body().path("status").asText());
        }

        assertEquals("accepted", status(id));
        assertEquals(1, db.count("friendships"));
    }

    @Test
    void parallelAcceptAndRejectEndInOneDecision() throws Exception {
        for (int round = 0; round < 20; round++) {
            db.execute("DELETE FROM friendships");
            long id = request();

            List<ApiResponse> responses = runTogether(List.of(() -> decide(id, "accept"), () -> decide(id, "reject")));
            ApiResponse accept = responses.get(0);
            ApiResponse reject = responses.get(1);

            String context = "раунд " + round + ": accept " + accept.status() + ", reject " + reject.status();
            assertEquals(200 + 409, accept.status() + reject.status(), context);
            boolean acceptWon = accept.status() == 200;
            (acceptWon ? reject : accept).assertError(409, "decision_conflict");
            assertEquals(acceptWon ? "accepted" : "rejected", status(id), context);
            assertEquals(acceptWon ? 1 : 0, db.count("friendships"), context);
        }
    }

    /** Запускает вызовы в разных потоках так, чтобы они стартовали одновременно. */
    private List<ApiResponse> runTogether(List<Supplier<ApiResponse>> calls) throws Exception {
        CountDownLatch ready = new CountDownLatch(calls.size());
        CountDownLatch go = new CountDownLatch(1);
        List<Future<ApiResponse>> futures = new ArrayList<>();
        for (Supplier<ApiResponse> call : calls) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                go.await();
                return call.get();
            }));
        }
        assertTrue(ready.await(10, TimeUnit.SECONDS), "Потоки не успели подготовиться к одновременному запуску");
        go.countDown();
        List<ApiResponse> responses = new ArrayList<>();
        for (Future<ApiResponse> future : futures) {
            responses.add(future.get(30, TimeUnit.SECONDS));
        }
        return responses;
    }

    private long request() throws Exception {
        return db.queryLong("INSERT INTO friend_requests (sender_id, recipient_id) VALUES (?, ?) RETURNING id",
                SENDER, RECIPIENT);
    }

    private ApiResponse decide(long id, String action) {
        return api.post("/friend-requests/" + id + "/" + action, null, RECIPIENT);
    }

    private String status(long id) throws Exception {
        return db.queryString("SELECT status FROM friend_requests WHERE id = ?", id);
    }
}
