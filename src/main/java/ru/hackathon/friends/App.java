package ru.hackathon.friends;

import ru.hackathon.friends.db.Transactions;
import ru.hackathon.friends.decisions.DecisionsModule;
import ru.hackathon.friends.friendships.FriendshipsModule;
import ru.hackathon.friends.http.ApiException;
import ru.hackathon.friends.http.Response;
import ru.hackathon.friends.http.Router;
import ru.hackathon.friends.referrals.ReferralsModule;
import ru.hackathon.friends.requests.FriendRequestsModule;
import ru.hackathon.friends.users.UsersModule;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.Map;

/** Общая точка сборки маршрутов для Main и тестового сервера. */
public final class App {
    private static final System.Logger LOG = System.getLogger(App.class.getName());

    private App() {
    }

    /** Регистрирует маршруты до запуска сервера. Модули получают общий объект Transactions. */
    public static void configure(Router router, Transactions transactions, DataSource database) {
        router.publicRoute("GET", "/health", request -> health(database));
        ReferralsModule.register(router, transactions);
        UsersModule.register(router, transactions);
        FriendRequestsModule.register(router, transactions);
        DecisionsModule.register(router, transactions);
        FriendshipsModule.register(router, transactions);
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
