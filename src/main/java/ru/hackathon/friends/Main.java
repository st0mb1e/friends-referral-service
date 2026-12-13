package ru.hackathon.friends;

import com.sun.net.httpserver.HttpServer;
import ru.hackathon.friends.db.Migrations;
import ru.hackathon.friends.db.Transactions;
import ru.hackathon.friends.db.UserLookup;
import ru.hackathon.friends.http.ApiException;
import ru.hackathon.friends.http.Response;
import ru.hackathon.friends.http.Router;

import javax.sql.DataSource;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.sql.SQLException;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class Main {
    private static final System.Logger LOG = System.getLogger(Main.class.getName());

    private Main() {
    }

    public static void main(String[] args) throws IOException, SQLException {
        Config config = Config.fromEnvironment(System.getenv());
        DataSource database = config.dataSource();
        Transactions transactions = new Transactions(database);
        new Migrations(transactions).apply();

        Router router = new Router(new UserLookup(database)::exists);
        router.publicRoute("GET", "/health", request -> health(database));

        HttpServer server = HttpServer.create(new InetSocketAddress(config.host(), config.port()), 0);
        ExecutorService workers = Executors.newFixedThreadPool(8);
        server.createContext("/", router);
        server.setExecutor(workers);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            server.stop(1);
            workers.shutdown();
        }));
        server.start();
        LOG.log(System.Logger.Level.INFO, "HTTP-сервер запущен на {0}:{1}", config.host(), config.port());
    }

    private static Response health(DataSource database) {
        try (var connection = database.getConnection()) {
            if (connection.isValid(2)) {
                return Response.ok(Map.of("status", "ok"));
            }
        } catch (SQLException failure) {
            LOG.log(System.Logger.Level.WARNING, "Проверка доступности БД завершилась ошибкой", failure);
        }
        throw new ApiException(503, "database_unavailable", "База данных недоступна");
    }
}
