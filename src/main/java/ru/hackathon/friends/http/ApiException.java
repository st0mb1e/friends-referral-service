package ru.hackathon.friends.http;

/** Бизнес-ошибка с HTTP-статусом и кодом. Router отдаёт её клиенту в JSON, Transactions откатывает транзакцию. */
public final class ApiException extends RuntimeException {
    private final int status;
    private final String code;

    public ApiException(int status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public int status() {
        return status;
    }

    public String code() {
        return code;
    }
}
