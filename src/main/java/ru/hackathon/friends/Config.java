package ru.hackathon.friends;

import org.postgresql.ds.PGSimpleDataSource;

import java.util.Map;

record Config(String host, int port, String databaseUrl, String databaseUser, String databasePassword) {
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

    PGSimpleDataSource dataSource() {
        PGSimpleDataSource database = new PGSimpleDataSource();
        database.setURL(databaseUrl);
        database.setUser(databaseUser);
        database.setPassword(databasePassword);
        database.setConnectTimeout(5);
        return database;
    }
}
