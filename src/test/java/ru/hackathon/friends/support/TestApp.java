package ru.hackathon.friends.support;

import com.sun.net.httpserver.HttpServer;
import ru.hackathon.friends.App;
import ru.hackathon.friends.db.Migrations;
import ru.hackathon.friends.db.UserLookup;
import ru.hackathon.friends.http.Router;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.sql.SQLException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Приложение с маршрутами из App.configure на свободном порту и схеме TestDatabase. */
public final class TestApp implements AutoCloseable {
    private final TestDatabase database;
    private HttpServer server;
    private ExecutorService workers;

    private TestApp(TestDatabase database) {
        this.database = database;
    }

    public static TestApp start(TestDatabase database) throws IOException, SQLException {
        TestApp app = new TestApp(database);
        app.boot();
        return app;
    }

    /** Остановить и поднять заново на тех же данных: проверка сохранности после перезапуска. */
    public void restart() throws IOException, SQLException {
        stop();
        boot();
    }

    public URI uri(String path) {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path);
    }

    public ApiClient client() {
        return new ApiClient(this);
    }

    @Override
    public void close() {
        stop();
    }

    private void boot() throws IOException, SQLException {
        new Migrations(database.transactions()).apply();
        Router router = new Router(new UserLookup(database.dataSource())::exists);
        App.configure(router, database.transactions(), database.dataSource());
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        workers = Executors.newFixedThreadPool(16);
        server.createContext("/", router);
        server.setExecutor(workers);
        server.start();
    }

    private void stop() {
        if (server != null) {
            server.stop(0);
            workers.shutdownNow();
            server = null;
        }
    }
}
