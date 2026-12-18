# Сценарий 7. Отклонение заявки

## Что проверяет

U3 отклоняет открытую заявку от U2 и получает `200` и статус `rejected`. Друзей у них нет. После этого U2 может отправить новую заявку.

## Зачем

Отказ не должен закрывать дорогу навсегда: ТЗ 3.4 прямо разрешает отправителю попробовать снова. При этом решение и сама заявка не удаляются, история остаётся в базе. Сценарий проверяет три вещи: статус, отсутствие дружбы и то, что отклонённая заявка не мешает новой.

## Как работает

Маршрут `POST /friend-requests/{requestId}/reject` идёт через тот же `DecisionsModule.decide`, что и принятие (сценарий 6):

1. `DecisionRepository.lock` блокирует заявку `SELECT … FOR UPDATE`.
2. `DecisionRules.apply`: отклонить может только получатель, из `pending` заявка переходит в `rejected`.
3. `DecisionRepository.updateStatus` записывает статус.

`Friendships.create` вызывается только при принятии, поэтому в `friendships` ничего не появляется.

Новая заявка проходит благодаря тому, как устроен индекс `friend_requests_one_pending_per_pair`: он частичный, `WHERE status = 'pending'`. Отклонённая заявка в него не входит, и вторая строка для той же пары вставляется без конфликта. Отправка (сценарий 4) ищет только открытые заявки, отклонённую она не находит.

Повтор того же решения возвращает `200` без изменений. Попытка сменить решение на противоположное, например принять уже отклонённую заявку, даёт `409 decision_conflict` (ТЗ 3.4).

## Запросы и ответы

```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests/1/reject -H 'X-User-Id: 3'
200 {"id":1,"status":"rejected"}
$ curl -s http://127.0.0.1:8080/friends -H 'X-User-Id: 2'
200 {"items":[]}
$ curl -s -X POST http://127.0.0.1:8080/friend-requests -H 'X-User-Id: 2' \
    -H 'Content-Type: application/json' -d '{"recipientId":3}'
200 {"id":2,"status":"pending"}
```

В базе две заявки: №1 `rejected` и №2 `pending`, в `friendships` пусто. Полный прогон: [docs/scenarios.md, сценарий 7](../scenarios.md#7-отклонение-заявки).

## Чем доказано

- [`AcceptanceTest.s07_rejectRequest`](../../src/test/java/ru/hackathon/friends/acceptance/AcceptanceTest.java#L188) проверяет сценарий целиком через HTTP.
- `DecisionsApiTest.rejectLeavesNoFriends`: статус и пустая `friendships`.
- `DecisionsApiTest.repeatRejectIsOk`, `changingDecisionIsConflict`: повтор решения и запрет его смены.
- `FriendRequestsApiTest.newRequestAfterRejectIsAllowed`: новая заявка после отказа.
- `scripts/scenarios.sh`, сценарий 7.

## Частые вопросы

**Почему не удалять отклонённую заявку?** ТЗ 3.4 требует сохранить информацию о заявке и решении. Строка остаётся со статусом `rejected`, новая заявка получает новый ID.

**Что будет, если U3 попробует принять заявку после отказа?** `409 decision_conflict`: решение по заявке уже принято, менять его нельзя. Чтобы подружиться, U2 отправляет новую заявку.
