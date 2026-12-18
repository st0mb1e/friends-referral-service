# Сценарий 15. Отмена заявки

## Что проверяет

U2 отправляет заявку U3. Попытка отмены от имени U3 возвращает `403`. U2 отменяет заявку дважды с ответом `200`. Она исчезает из входящих U3. Попытка принять её даёт `409`. Новая заявка от U2 получает другой ID.

## Зачем

Отправитель может передумать, пока заявка открыта. Получатель должен видеть только заявки, по которым ещё можно принять решение.

## Как работает

Метод `DecisionsModule.decide` блокирует строку заявки через `DecisionRepository.lock`. Метод `DecisionRules.apply` проверяет отправителя и статус. При первой отмене `DecisionRepository.updateStatus` меняет `pending` на `cancelled`. Повтор той же операции возвращает текущий статус. Индекс `friend_requests_one_pending_per_pair` учитывает только открытые строки, поэтому отмена освобождает пару для новой заявки.

## Запросы и ответы

```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests/1/cancel -H 'X-User-Id: 3'
403 {"code":"not_request_sender","message":"Отменить заявку может только её отправитель"}

$ curl -s -X POST http://127.0.0.1:8080/friend-requests/1/cancel -H 'X-User-Id: 2'
200 {"id":1,"status":"cancelled"}

$ curl -s -X POST http://127.0.0.1:8080/friend-requests -H 'X-User-Id: 2' -H 'Content-Type: application/json' -d '{"recipientId":3}'
200 {"id":2,"status":"pending"}
```

[Повторная отмена, попытка принять старую заявку и проверка обеих строк](../scenarios.md#15-отмена-заявки).

## Чем доказано

- `CancelApiTest.otherUserCannotCancel` проверяет права отправителя.
- `CancelApiTest.cancelTwiceIsOk` и `CancelApiTest.cannotAcceptCancelled` проверяют повтор и попытку изменить решение.
- `CancelApiTest.newRequestAfterCancel` проверяет новую заявку после отмены.
- `scripts/scenarios.sh` проверяет историю заявок и отсутствие дружбы в сценарии 15.

## Частые вопросы

**Можно ли отменить уже принятую заявку?** Отмена вернёт `409 decision_conflict`. Дружбу можно удалить отдельным запросом `DELETE /friends/{friendId}`.
