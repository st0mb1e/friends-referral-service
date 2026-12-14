package ru.hackathon.friends.referrals;

import ru.hackathon.friends.db.Transactions;
import ru.hackathon.friends.http.Request;
import ru.hackathon.friends.http.Response;
import ru.hackathon.friends.http.Router;

import java.sql.SQLException;

public final class ReferralsModule {
    private final Transactions transactions;

    private ReferralsModule(Transactions transactions) {
        this.transactions = transactions;
    }

    public static void register(Router router, Transactions transactions) {
        ReferralsModule module = new ReferralsModule(transactions);
        router.protectedRoute("GET", "/me/referrals", module::invitees);
    }

    /** Обработчик GET /me/referrals. */
    Response invitees(Request request) throws SQLException {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }
}
