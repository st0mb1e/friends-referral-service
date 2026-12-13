package ru.hackathon.friends.decisions;

/** Таблица переходов статуса без обращения к БД. */
public final class DecisionRules {
    private DecisionRules() {
    }

    /**
     * Проверяет права и переход. Чужая заявка: ApiException 403;
     * смена уже принятого решения: ApiException 409 decision_conflict.
     */
    public static Outcome apply(LockedRequest request, long userId, Decision decision) {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }
}
