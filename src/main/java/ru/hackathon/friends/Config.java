package ru.hackathon.friends;

import org.postgresql.ds.PGSimpleDataSource;

import java.util.Map;

/** Настройки из переменных окружения. Значения по умолчанию подходят к базе из compose.yaml. */
record Config(String host, int port, String databaseUrl, String databaseUser, String databasePassword) {
    private static final int CONNECT_TIMEOUT_SECONDS = 5;

    /**
     * Читает настройки из окружения.
     *
     * @throws IllegalArgumentException если HTTP_PORT не число от 1 до 65535
     */
    static Config fromEnvironment(Map<String, String> environment) {
        int port = Integer.parseInt(environment.getOrDefault("HTTP_PORT", "8080"));
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("HTTP_PORT должен быть в диапазоне 1–65535");
        }
        return new Config(
                environment.getOrDefault("HTTP_HOST", "127.0.0.1"),
                port,
                environment.getOrDefault("DB_URL", "jdbc:postgresql://127.0.0.1:55432/friends"),
                environment.getOrDefault("DB_USER", "friends"),
                environment.getOrDefault("DB_PASSWORD", "friends")
        );
    }

    /** Источник соединений PostgreSQL по этим настройкам. */
    PGSimpleDataSource dataSource() {
        PGSimpleDataSource database = new PGSimpleDataSource();
        database.setURL(databaseUrl);
        database.setUser(databaseUser);
        database.setPassword(databasePassword);
        database.setConnectTimeout(CONNECT_TIMEOUT_SECONDS);
        return database;
    }
}
