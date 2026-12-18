package ru.hackathon.friends.db;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Применяет SQL-миграции из resources/db/migration по порядку при старте приложения.
 * Применённые версии записываются в schema_migrations, повторный старт их пропускает.
 */
public final class Migrations {
    private static final System.Logger LOG = System.getLogger(Migrations.class.getName());
    /** Под этой блокировкой два экземпляра, стартующие одновременно, не применят миграции дважды. */
    private static final long LOCK_KEY = 7068195031253372247L;
    private static final List<String> FILES = List.of(
            "V001__users.sql",
            "V002__referrals.sql",
            "V003__friend_requests.sql",
            "V004__friendships.sql",
            "V005__friend_request_cancelled.sql"
    );

    private final Transactions transactions;

    public Migrations(Transactions transactions) {
        this.transactions = transactions;
    }

    /** Применяет недостающие миграции в одной транзакции под advisory-блокировкой. */
    public void apply() throws SQLException {
        transactions.run(connection -> {
            try (var statement = connection.createStatement()) {
                // PostgreSQL снимает блокировку при завершении транзакции с миграциями.
                statement.execute("SELECT pg_advisory_xact_lock(" + LOCK_KEY + ")");
                statement.execute("""
                        CREATE TABLE IF NOT EXISTS schema_migrations (
                            version text PRIMARY KEY,
                            applied_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
                        )
                        """);

                Set<String> applied = new HashSet<>();
                try (var rows = statement.executeQuery("SELECT version FROM schema_migrations")) {
                    while (rows.next()) {
                        applied.add(rows.getString("version"));
                    }
                }

                try (var register = connection.prepareStatement("INSERT INTO schema_migrations (version) VALUES (?)")) {
                    for (String file : FILES) {
                        if (!applied.contains(file)) {
                            statement.execute(readSql(file));
                            register.setString(1, file);
                            register.executeUpdate();
                            LOG.log(System.Logger.Level.INFO, "Применена миграция {0}", file);
                        }
                    }
                }
            }
            return null;
        });
    }

    private static String readSql(String file) {
        try (var input = Migrations.class.getResourceAsStream("/db/migration/" + file)) {
            if (input == null) {
                throw new IllegalStateException("Не найден файл миграции " + file);
            }
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException failure) {
            throw new UncheckedIOException("Ошибка чтения миграции " + file, failure);
        }
    }
}
