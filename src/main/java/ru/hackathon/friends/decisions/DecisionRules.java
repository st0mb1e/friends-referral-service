package ru.hackathon.friends.decisions;

import ru.hackathon.friends.http.ApiException;
import ru.hackathon.friends.requests.FriendRequestStatus;

/** Таблица переходов статуса без обращения к БД. */
public final class DecisionRules {
    private DecisionRules() {
    }

    /**
     * Проверяет права и переход. Чужая заявка: ApiException 403;
     * смена уже принятого решения: ApiException 409 decision_conflict.
     */
    public static Outcome apply(LockedRequest request, long userId, Decision decision) {
        if (decision == Decision.CANCEL) {
            if (userId != request.senderId()) {
                throw new ApiException(403, "not_request_sender", "Отменить заявку может только её отправитель");
            }
        } else if (userId != request.recipientId()) {
            throw new ApiException(403, "not_request_recipient", "Принять или отклонить заявку может только её получатель");
        }
        if (request.status() == decision.target()) {
            return new Outcome(request.status(), false);
        }
        if (request.status() == FriendRequestStatus.PENDING) {
            return new Outcome(decision.target(), true);
        }
        if (request.status() == FriendRequestStatus.CANCELLED) {
            throw new ApiException(409, "decision_conflict",
                    "Заявка отменена отправителем, решение по ней принять нельзя");
        }
        throw new ApiException(409, "decision_conflict", "Решение по заявке уже принято, изменить его нельзя");
    }
}
