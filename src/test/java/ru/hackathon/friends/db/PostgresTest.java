package ru.hackathon.friends.db;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.postgresql.ds.PGSimpleDataSource;
import ru.hackathon.friends.http.Response;
import ru.hackathon.friends.http.Router;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".+")
class PostgresTest {
    private PGSimpleDataSource administrator;
    private String schema;
    private Transactions transactions;

    @BeforeEach
    void migrateEmptySchema() throws SQLException {
        administrator = dataSource();
        schema = "test_" + UUID.randomUUID().toString().replace("-", "");
        try (var connection = administrator.getConnection(); var statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + schema);
        }
        transactions = new Transactions(schemaDataSource());
        new Migrations(transactions).apply();
    }

    @AfterEach
    void removeTestSchema() throws SQLException {
        if (schema != null) {
            try (var connection = administrator.getConnection(); var statement = connection.createStatement()) {
                statement.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
            }
        }
    }

    @Test
    void rollbackRestoresTheStateWhenRecordingAReferralFails() throws SQLException {
        transactions.run(connection -> insertUser(connection, "inviter", "DEMO0001"));

        SQLException failure = assertThrows(SQLException.class, () -> transactions.run(connection -> {
            long invitee = insertUser(connection, "invitee", "DEMO0002");
            try (var statement = connection.prepareStatement(
                    "INSERT INTO referrals (invitee_id, inviter_id) VALUES (?, ?)")) {
                statement.setLong(1, invitee);
                statement.setLong(2, 0);
                statement.executeUpdate();
            }
            return null;
        }));

        assertEquals("23503", failure.getSQLState());
        assertEquals(1, rowCount("users"));
        assertEquals(0, rowCount("referrals"));
    }

    @Test
    void bothDirectionsShareThePendingRequestConstraint() throws SQLException {
        long first = transactions.run(connection -> insertUser(connection, "first", "DEMO0001"));
        long second = transactions.run(connection -> insertUser(connection, "second", "DEMO0002"));
        transactions.run(connection -> insertRequest(connection, first, second));

        SQLException conflict = assertThrows(SQLException.class,
                () -> transactions.run(connection -> insertRequest(connection, second, first)));
        assertEquals("23505", conflict.getSQLState());

        transactions.run(connection -> {
            try (var statement = connection.createStatement()) {
                return statement.executeUpdate("UPDATE friend_requests SET status = 'rejected'");
            }
        });
        transactions.run(connection -> insertRequest(connection, second, first));
        assertEquals(2, rowCount("friend_requests"));
    }

    @Test
    void secondStartupKeepsTheUserAndEnablesProtectedRequests() throws Exception {
        long id = transactions.run(connection -> insertUser(connection, "persisted", "DEMO0003"));
        PGSimpleDataSource reopened = schemaDataSource();
        new Migrations(new Transactions(reopened)).apply();
        assertEquals(5, rowCount("schema_migrations"));

        Router router = new Router(new UserLookup(reopened)::exists);
        router.protectedRoute("GET", "/me", request -> Response.ok(Map.of("id", request.userId())));
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", router);
        server.start();
        try {
            HttpClient client = HttpClient.newHttpClient();
            URI endpoint = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/me");
            var valid = getAs(client, endpoint, id);
            assertEquals(200, valid.statusCode());
            assertEquals("{\"id\":" + id + "}", valid.body());
            assertEquals(401, getAs(client, endpoint, id + 1).statusCode());
        } finally {
            server.stop(0);
        }
    }

    private PGSimpleDataSource schemaDataSource() {
        PGSimpleDataSource database = dataSource();
        database.setCurrentSchema(schema);
        return database;
    }

    private static PGSimpleDataSource dataSource() {
        PGSimpleDataSource database = new PGSimpleDataSource();
        database.setURL(System.getenv("TEST_DB_URL"));
        database.setUser(System.getenv().getOrDefault("TEST_DB_USER", "friends"));
        database.setPassword(System.getenv().getOrDefault("TEST_DB_PASSWORD", "friends"));
        database.setConnectTimeout(5);
        return database;
    }

    private int rowCount(String table) throws SQLException {
        return transactions.run(connection -> {
            try (var statement = connection.createStatement();
                 var row = statement.executeQuery("SELECT count(*) FROM " + table)) {
                row.next();
                return row.getInt(1);
            }
        });
    }

    private static long insertUser(Connection connection, String login, String referralCode) throws SQLException {
        try (var insert = connection.prepareStatement(
                "INSERT INTO users (login, referral_code) VALUES (?, ?) RETURNING id")) {
            insert.setString(1, login);
            insert.setString(2, referralCode);
            try (var rows = insert.executeQuery()) {
                rows.next();
                return rows.getLong("id");
            }
        }
    }

    private static int insertRequest(Connection connection, long sender, long recipient) throws SQLException {
        try (var insert = connection.prepareStatement(
                "INSERT INTO friend_requests (sender_id, recipient_id) VALUES (?, ?)")) {
            insert.setLong(1, sender);
            insert.setLong(2, recipient);
            return insert.executeUpdate();
        }
    }

    private static HttpResponse<String> getAs(HttpClient client, URI endpoint, long id) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(endpoint)
                .timeout(Duration.ofSeconds(5))
                .header("X-User-Id", Long.toString(id))
                .GET()
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
