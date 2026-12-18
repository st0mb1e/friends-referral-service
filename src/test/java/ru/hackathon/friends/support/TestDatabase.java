package ru.hackathon.friends.support;

import org.postgresql.ds.PGSimpleDataSource;
import ru.hackathon.friends.db.Migrations;
import ru.hackathon.friends.db.Transactions;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.UUID;

/** Отдельная схема PostgreSQL на тест с применёнными миграциями, close() её удаляет. */
public final class TestDatabase implements AutoCloseable {
    private final String schema;
    private final PGSimpleDataSource dataSource;
    private final Transactions transactions;

    private TestDatabase(String schema) {
        this.schema = schema;
        this.dataSource = connect();
        this.dataSource.setCurrentSchema(schema);
        this.transactions = new Transactions(dataSource);
    }

    /** Создаёт схему и применяет миграции. При ошибке удаляет созданную схему. */
    public static TestDatabase create() throws SQLException {
        String schema = "test_" + UUID.randomUUID().toString().replace("-", "");
        TestDatabase database = new TestDatabase(schema);
        try (var connection = connect().getConnection(); var statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + schema);
        }
        try {
            new Migrations(database.transactions).apply();
            return database;
        } catch (SQLException | RuntimeException failure) {
            try {
                database.close();
            } catch (SQLException cleanupFailure) {
                failure.addSuppressed(cleanupFailure);
            }
            throw failure;
        }
    }

    /** Источник соединений, привязанный к схеме теста. */
    public DataSource dataSource() {
        return dataSource;
    }

    /** Транзакции на схеме теста, как у приложения. */
    public Transactions transactions() {
        return transactions;
    }

    /** Пользователи U1–U5 из ТЗ: ID 1–5, логины user1–user5, коды DEMO0001–DEMO0005. */
    public void seedDemoUsers() throws SQLException {
        execute("INSERT INTO users (login, referral_code) "
                + "SELECT 'user' || g, 'DEMO000' || g FROM generate_series(1, 5) AS g");
    }

    /** Вставляет пользователя напрямую в базу и возвращает его ID. */
    public long insertUser(String login, String referralCode) throws SQLException {
        return queryLong("INSERT INTO users (login, referral_code) VALUES (?, ?) RETURNING id", login, referralCode);
    }

    /** Число строк в таблице. */
    public long count(String table) throws SQLException {
        return queryLong("SELECT count(*) FROM " + table);
    }

    /** Первая колонка первой строки, например count(*) с условием. */
    public long queryLong(String sql, Object... args) throws SQLException {
        return transactions.run(connection -> {
            try (var statement = connection.prepareStatement(sql)) {
                bind(statement, args);
                try (var rows = statement.executeQuery()) {
                    if (!rows.next()) {
                        throw new IllegalStateException("Запрос не вернул строк: " + sql);
                    }
                    return rows.getLong(1);
                }
            }
        });
    }

    /** Первая колонка первой строки как текст; null, если строк нет. */
    public String queryString(String sql, Object... args) throws SQLException {
        return transactions.run(connection -> {
            try (var statement = connection.prepareStatement(sql)) {
                bind(statement, args);
                try (var rows = statement.executeQuery()) {
                    return rows.next() ? rows.getString(1) : null;
                }
            }
        });
    }

    /** Подготовка состояния: INSERT, UPDATE или DELETE с параметрами. */
    public int execute(String sql, Object... args) throws SQLException {
        return transactions.run(connection -> {
            try (var statement = connection.prepareStatement(sql)) {
                bind(statement, args);
                return statement.executeUpdate();
            }
        });
    }

    @Override
    public void close() throws SQLException {
        try (var connection = connect().getConnection(); var statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        }
    }

    private static void bind(java.sql.PreparedStatement statement, Object[] args) throws SQLException {
        for (int index = 0; index < args.length; index++) {
            statement.setObject(index + 1, args[index]);
        }
    }

    private static PGSimpleDataSource connect() {
        PGSimpleDataSource database = new PGSimpleDataSource();
        database.setURL(System.getenv("TEST_DB_URL"));
        database.setUser(System.getenv().getOrDefault("TEST_DB_USER", "friends"));
        database.setPassword(System.getenv().getOrDefault("TEST_DB_PASSWORD", "friends"));
        database.setConnectTimeout(5);
        return database;
    }
}
