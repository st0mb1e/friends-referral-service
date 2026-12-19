# Сценарий 6. Принятие заявки

## Что проверяет

U3 принимает открытую заявку от U2 и получает `200` и статус `accepted`. Оба появляются в списках друзей друг друга, каждый по одному разу.

## Зачем

Это момент, когда появляется дружба (ТЗ 3.3). Здесь меняются две таблицы сразу: статус заявки и связь в `friendships`. Если одна запись пройдёт, а другая нет, получится принятая заявка без дружбы или дружба при открытой заявке. ТЗ также требует двусторонней связи без повторов: каждый видит другого ровно один раз.

## Как работает

Маршрут `POST /friend-requests/{requestId}/accept` защищённый. `Request.pathId` разбирает ID из пути, нечисловой или неположительный ID даёт `400 invalid_id`.

`DecisionsModule.decide` выполняется в одной транзакции:

1. `DecisionRepository.lock` читает заявку с `SELECT … FOR UPDATE`. Строка заблокирована до конца транзакции, второе решение по той же заявке ждёт. Нет заявки, значит `404 request_not_found`.
2. `DecisionRules.apply` проверяет права и переход без обращения к базе. Принять может только получатель, иначе `403 not_request_recipient` (сценарий 8). Из `pending` заявка переходит в `accepted`.
3. `DecisionRepository.updateStatus` записывает новый статус.
4. `Friendships.create` вставляет пару в `friendships`.

Дружба хранится одной строкой: меньший ID в `user_low_id`, больший в `user_high_id`. Это держат первичный ключ `(user_low_id, user_high_id)` и ограничение `friendships_ordered_pair` (`user_low_id < user_high_id`). Пара (2, 3) и пара (3, 2) в базе одна и та же строка, поэтому половинчатой дружбы, когда один видит другого, а второй нет, быть не может. Вставка идёт с `ON CONFLICT DO NOTHING`, так что повторный вызов дубля не создаёт.

## Запросы и ответы

```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests/1/accept -H 'X-User-Id: 3'
200 {"id":1,"status":"accepted"}
$ curl -s http://127.0.0.1:8080/friends -H 'X-User-Id: 2'
200 {"items":[{"id":3,"login":"user3"}]}
$ curl -s http://127.0.0.1:8080/friends -H 'X-User-Id: 3'
200 {"items":[{"id":2,"login":"user2"}]}
```

В базе заявка №1 в статусе `accepted` и одна строка (2, 3) в `friendships`. Полный прогон: [docs/scenarios.md, сценарий 6](../scenarios.md#6-принятие-заявки).

## Чем доказано

- [`AcceptanceTest.s06_acceptRequest`](../../src/test/java/ru/hackathon/friends/acceptance/AcceptanceTest.java#L170) проверяет сценарий целиком через HTTP.
- `DecisionsApiTest.acceptCreatesFriendship`: статус `accepted` и одна строка (2, 3) в `friendships`.
- `FriendshipsApiTest.friendsListedOnBothSides`: после появления пары оба видят друг друга.
- `DecisionRulesTest.transitionTable`: все переходы статуса.
- `FriendshipsTest.createStoresOrderedPair`, `existsIgnoresArgumentOrder`: пара хранится упорядоченной, порядок аргументов не важен.
- `DecisionsApiTest.unknownRequestIs404`, `invalidIdIs400`: ошибки ID заявки.
- `DecisionsConcurrencyTest.parallelAcceptsCreateOneFriendship` и `parallelAcceptAndRejectEndInOneDecision`: одновременные решения по одной заявке оставляют одно решение и не больше одной дружбы.
- `scripts/scenarios.sh`, сценарий 6.

## Частые вопросы

**Зачем `FOR UPDATE`?** Без блокировки два запроса могли бы одновременно прочитать `pending`, и один принял бы заявку, а другой отклонил. С блокировкой второй запрос ждёт и видит уже записанное решение.

**Почему не две строки на дружбу, по одной на сторону?** Две строки надо вставлять и удалять вместе, и любая ошибка оставит половину. Одна строка с упорядоченной парой исключает это схемой.
