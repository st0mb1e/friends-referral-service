package ru.hackathon.friends.requests;

import org.junit.jupiter.api.Test;
import ru.hackathon.friends.http.ApiException;
import ru.hackathon.friends.support.DatabaseTest;
import ru.hackathon.friends.support.TestApp;
import ru.hackathon.friends.support.TestDatabase;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Проверяет повторную отправку во время принятия ранее открытой заявки. */
@DatabaseTest
final class SendDuringAcceptTest {
    @Test
    void repeatCannotOpenAnotherRequestForFriends() throws Exception {
        try (var db = TestDatabase.create(); var app = TestApp.start(db)) {
            db.seedDemoUsers();
            var api = app.client();
            long original = api.post("/friend-requests", "{\"recipientId\":3}", 2).assertStatus(200).id();

            var failure = assertThrows(ApiException.class, () -> db.transactions().run(connection -> {
                Connection timed = acceptBeforePendingLookup(connection, () ->
                        api.post("/friend-requests/" + original + "/accept", null, 3).assertStatus(200));
                return FriendRequestsModule.send(timed, 2, 3);
            }));

            assertEquals(409, failure.status());
            assertEquals("already_friends", failure.code());
            assertEquals(1, db.count("friendships"));
            assertEquals(1, db.count("friend_requests"));
            assertEquals(0, db.queryLong("SELECT count(*) FROM friend_requests WHERE status = 'pending'"));
            assertEquals("accepted", db.queryString("SELECT status FROM friend_requests WHERE id = ?", original));
        }
    }

    /**
     * Между проверкой дружбы и поиском заявки получатель принимает её по HTTP.
     * Порядок задаётся без задержек, все запросы выполняет PostgreSQL.
     */
    private static Connection acceptBeforePendingLookup(Connection connection, Runnable accept) {
        var accepted = new AtomicBoolean();
        return (Connection) Proxy.newProxyInstance(SendDuringAcceptTest.class.getClassLoader(),
                new Class<?>[]{Connection.class}, (proxy, method, args) -> {
                    if (method.getName().equals("prepareStatement") && args[0] instanceof String sql
                            && sql.contains("FROM friend_requests") && accepted.compareAndSet(false, true)) {
                        accept.run();
                    }
                    try {
                        return method.invoke(connection, args);
                    } catch (InvocationTargetException error) {
                        throw error.getCause();
                    }
                });
    }
}
