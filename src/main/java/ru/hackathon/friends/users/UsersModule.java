package ru.hackathon.friends.users;

import ru.hackathon.friends.db.Transactions;
import ru.hackathon.friends.http.ApiException;
import ru.hackathon.friends.http.Request;
import ru.hackathon.friends.http.Response;
import ru.hackathon.friends.http.Router;
import ru.hackathon.friends.referrals.Referrals;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Optional;

/** Регистрация пользователя и выдача его постоянного кода. */
public final class UsersModule {
    static final int MAX_LOGIN_LENGTH = 64;

    private final Transactions transactions;

    private UsersModule(Transactions transactions) {
        this.transactions = transactions;
    }

    /** Подключает маршруты регистрации и выдачи кода. */
    public static void register(Router router, Transactions transactions) {
        UsersModule module = new UsersModule(transactions);
        router.publicRoute("POST", "/users", module::registerUser);
        router.protectedRoute("GET", "/me/referral-code", module::referralCode);
    }

    /** Обработчик POST /users и POST /users?ref=CODE. */
    Response registerUser(Request request) throws IOException, SQLException {
        RegisterRequest body = request.json(RegisterRequest.class);
        String login = validLogin(body.login());
        String code = chooseReferralCode(body.referralCode(), request.query("ref"));
        RegisterResponse response = transactions.run(connection -> {
            NewUser user = UserRepository.insert(connection, login);
            Long inviterId = code == null ? null : Referrals.attach(connection, user.id(), code);
            return new RegisterResponse(user.id(), user.login(), user.referralCode(), inviterId);
        });
        return Response.ok(response);
    }

    /** Обработчик GET /me/referral-code. */
    Response referralCode(Request request) throws SQLException {
        String code = transactions.run(connection -> UserRepository.findReferralCode(connection, request.userId()));
        return Response.ok(new ReferralCodeResponse(code));
    }

    /**
     * Логин без пробелов по краям, так что {@code " user1 "} совпадает с {@code "user1"}.
     *
     * @throws ApiException 400 invalid_login, если логин пустой или длиннее 64 символов
     */
    static String validLogin(String login) {
        String stripped = login == null ? "" : login.strip();
        if (stripped.isEmpty() || stripped.length() > MAX_LOGIN_LENGTH) {
            throw new ApiException(400, "invalid_login", "Логин должен быть непустой строкой не длиннее 64 символов");
        }
        return stripped;
    }

    /**
     * Код приглашения из тела и из ?ref= после нормализации; null, если кода нет.
     * Если оба переданы и различаются, бросает ApiException 400 conflicting_referral_code.
     *
     * @throws ApiException 400 conflicting_referral_code, если коды различаются
     */
    static String chooseReferralCode(String fromBody, Optional<String> fromLink) {
        String body = Referrals.normalize(fromBody);
        String link = fromLink.map(Referrals::normalize).orElse(null);
        if (body != null && link != null && !body.equals(link)) {
            throw new ApiException(400, "conflicting_referral_code",
                    "Код приглашения в ссылке и в теле запроса различается");
        }
        return body != null ? body : link;
    }
}
