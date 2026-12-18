package ru.hackathon.friends.http;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.type.LogicalType;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Находит обработчик по методу и пути, проверяет X-User-Id на защищённых маршрутах и отдаёт ответ в JSON. */
public final class Router implements HttpHandler {
    private static final System.Logger LOG = System.getLogger(Router.class.getName());

    private final ObjectMapper mapper = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .withCoercionConfig(LogicalType.Textual, strings -> strings
                    .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail))
            .build();
    private final List<Route> routes = new ArrayList<>();
    private final UserExists users;

    /** {@code users} проверяет, что пользователь из X-User-Id существует. */
    public Router(UserExists users) {
        this.users = users;
    }

    /** Маршрут без X-User-Id. Параметры пути пишутся в фигурных скобках. */
    public void publicRoute(String method, String template, Handler handler) {
        routes.add(new Route(method, template.split("/", -1), false, handler));
    }

    /** Маршрут только для существующего пользователя из X-User-Id, иначе 401 invalid_user_id. */
    public void protectedRoute(String method, String template, Handler handler) {
        routes.add(new Route(method, template.split("/", -1), true, handler));
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        try {
            Response response;
            try {
                response = dispatch(exchange);
            } catch (ApiException failure) {
                response = error(failure.status(), failure.code(), failure.getMessage());
            } catch (SQLException | RuntimeException failure) {
                LOG.log(System.Logger.Level.ERROR, "Ошибка обработки HTTP-запроса", failure);
                response = error(500, "internal_error", "Внутренняя ошибка сервиса");
            }

            if (response.status() == 204) {
                exchange.sendResponseHeaders(204, -1);
                return;
            }
            byte[] body = mapper.writeValueAsBytes(response.body());
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            exchange.sendResponseHeaders(response.status(), body.length);
            exchange.getResponseBody().write(body);
        } finally {
            exchange.close();
        }
    }

    private Response dispatch(HttpExchange exchange) throws SQLException, IOException {
        String[] path = exchange.getRequestURI().getPath().split("/", -1);
        Set<String> allowed = new LinkedHashSet<>();
        for (Route route : routes) {
            Map<String, String> parameters = route.match(path);
            if (parameters != null) {
                if (route.method().equals(exchange.getRequestMethod())) {
                    Long userId = route.requiresUser() ? identify(exchange) : null;
                    return route.handler().handle(new Request(exchange, mapper, parameters, userId));
                }
                allowed.add(route.method());
            }
        }
        if (!allowed.isEmpty()) {
            exchange.getResponseHeaders().set("Allow", String.join(", ", allowed));
            throw new ApiException(405, "method_not_allowed", "Метод HTTP недоступен для этого маршрута");
        }
        throw new ApiException(404, "route_not_found", "Маршрут не найден");
    }

    private long identify(HttpExchange exchange) throws SQLException {
        List<String> header = exchange.getRequestHeaders().get("X-User-Id");
        if (header == null || header.size() != 1) {
            throw unauthorized();
        }
        long userId;
        try {
            userId = Request.parseId(header.get(0));
        } catch (NumberFormatException failure) {
            throw unauthorized();
        }
        if (!users.exists(userId)) {
            throw unauthorized();
        }
        return userId;
    }

    private static ApiException unauthorized() {
        return new ApiException(401, "invalid_user_id", "Укажите ID существующего пользователя в X-User-Id");
    }

    private static Response error(int status, String code, String message) {
        return new Response(status, new ErrorBody(code, message));
    }

    /** Тело ошибки. Поля всегда идут в порядке code, message. */
    private record ErrorBody(String code, String message) {
    }

    /** Обработчик маршрута. ApiException из него становится ответом с тем же статусом и кодом. */
    @FunctionalInterface
    public interface Handler {
        Response handle(Request request) throws IOException, SQLException;
    }

    /** Проверка, что пользователь с таким ID есть в базе. */
    @FunctionalInterface
    public interface UserExists {
        boolean exists(long id) throws SQLException;
    }

    private record Route(String method, String[] template, boolean requiresUser, Handler handler) {
        Map<String, String> match(String[] path) {
            if (path.length != template.length) {
                return null;
            }
            Map<String, String> parameters = new HashMap<>();
            for (int index = 0; index < template.length; index++) {
                String segment = template[index];
                if (segment.startsWith("{") && segment.endsWith("}") && !path[index].isEmpty()) {
                    parameters.put(segment.substring(1, segment.length() - 1), path[index]);
                } else if (!segment.equals(path[index])) {
                    return null;
                }
            }
            return parameters;
        }
    }
}
