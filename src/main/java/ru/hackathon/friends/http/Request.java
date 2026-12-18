package ru.hackathon.friends.http;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;

/** Запрос, который получает обработчик маршрута. */
public final class Request {
    private static final int MAX_JSON_BYTES = 64 * 1024;

    private final HttpExchange exchange;
    private final ObjectMapper mapper;
    private final Map<String, String> parameters;
    private final Long userId;

    Request(HttpExchange exchange, ObjectMapper mapper, Map<String, String> parameters, Long userId) {
        this.exchange = exchange;
        this.mapper = mapper;
        this.parameters = parameters;
        this.userId = userId;
    }

    /**
     * ID пользователя из X-User-Id, уже проверенный Router.
     *
     * @throws IllegalStateException если маршрут публичный
     */
    public long userId() {
        if (userId == null) {
            throw new IllegalStateException("Идентификатор пользователя доступен на защищённых маршрутах");
        }
        return userId;
    }

    /**
     * Положительный ID из параметра пути {@code {name}}.
     *
     * @throws ApiException 400 invalid_id, если там не положительное целое
     */
    public long pathId(String name) {
        try {
            return parseId(parameters.get(name));
        } catch (NumberFormatException failure) {
            throw new ApiException(400, "invalid_id", "Ожидается положительный ID в параметре " + name);
        }
    }

    /**
     * Первое значение параметра адресной строки (?name=value), декодированное из URL.
     * На адрес с неверной %-последовательностью HttpServer сам отвечает 400, сюда он не доходит.
     */
    public Optional<String> query(String name) {
        String raw = exchange.getRequestURI().getRawQuery();
        if (raw == null) {
            return Optional.empty();
        }
        for (String pair : raw.split("&")) {
            int separator = pair.indexOf('=');
            String key = separator < 0 ? pair : pair.substring(0, separator);
            String value = separator < 0 ? "" : pair.substring(separator + 1);
            if (URLDecoder.decode(key, StandardCharsets.UTF_8).equals(name)) {
                return Optional.of(URLDecoder.decode(value, StandardCharsets.UTF_8));
            }
        }
        return Optional.empty();
    }

    /**
     * Тело запроса, прочитанное как JSON указанного типа.
     *
     * @throws ApiException 400 invalid_json, если тело не JSON, пустое, больше 64 КиБ,
     *                      с лишним полем или с полем другого типа
     */
    public <T> T json(Class<T> type) throws IOException {
        byte[] bytes = exchange.getRequestBody().readNBytes(MAX_JSON_BYTES + 1);
        if (bytes.length > MAX_JSON_BYTES) {
            throw new ApiException(400, "invalid_json", "Размер тела запроса превышает 64 КиБ");
        }
        try {
            T value = mapper.readValue(bytes, type);
            if (value == null) {
                throw invalidJson();
            }
            return value;
        } catch (JsonProcessingException failure) {
            throw invalidJson();
        }
    }

    static long parseId(String value) {
        if (value == null || !value.matches("[0-9]+")) {
            throw new NumberFormatException();
        }
        long id = Long.parseLong(value);
        if (id == 0) {
            throw new NumberFormatException();
        }
        return id;
    }

    private static ApiException invalidJson() {
        return new ApiException(400, "invalid_json", "Тело запроса содержит некорректный JSON");
    }
}
