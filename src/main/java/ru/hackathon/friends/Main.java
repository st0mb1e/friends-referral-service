package ru.hackathon.friends;

import com.sun.net.httpserver.HttpServer;
import ru.hackathon.friends.db.Migrations;
import ru.hackathon.friends.db.Transactions;
import ru.hackathon.friends.db.UserLookup;
import ru.hackathon.friends.http.Router;

import javax.sql.DataSource;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.sql.SQLException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Читает настройки, применяет миграции и запускает HTTP-сервер. */
public final class Main {
    private static final System.Logger LOG = System.getLogger(Main.class.getName());
    private static final int WORKER_THREADS = 8;
    private static final int STOP_DELAY_SECONDS = 1;

    private Main() {
    }

    public static void main(String[] args) throws IOException, SQLException {
        Config config = Config.fromEnvironment(System.getenv());
        DataSource database = config.dataSource();
        Transactions transactions = new Transactions(database);
        new Migrations(transactions).apply();

        Router router = new Router(new UserLookup(database)::exists);
        App.configure(router, transactions, database);

        HttpServer server = HttpServer.create(new InetSocketAddress(config.host(), config.port()), 0);
        ExecutorService workers = Executors.newFixedThreadPool(WORKER_THREADS);
        server.createContext("/", router);
        server.setExecutor(workers);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            server.stop(STOP_DELAY_SECONDS);
            workers.shutdown();
        }));
        server.start();
        LOG.log(System.Logger.Level.INFO, "HTTP-сервер запущен на {0}:{1}",
                config.host(), String.valueOf(config.port()));
    }
}
