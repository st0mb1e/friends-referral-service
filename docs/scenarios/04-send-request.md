# Сценарий 4. Отправка заявки

## Что проверяет

U2 отправляет заявку U3 и получает `200`, ID заявки и статус `pending`. В базе одна открытая заявка, дружбы нет.

## Зачем

Дружба в сервисе появляется только по согласию: сначала заявка, потом решение получателя (ТЗ 3.1). Сценарий проверяет первый шаг и то, что сама заявка друзьями не делает. ТЗ 3.1 определяет ответ, когда заявка отправлена самому себе, получателя нет, пользователи уже друзья или открытая заявка уже есть в ту же либо в обратную сторону. Сервис проверяет эти условия всегда в одном порядке, и если подходят сразу несколько, ответ определяет первое.

## Как работает

Маршрут `POST /friend-requests` защищённый, отправитель берётся из `X-User-Id`, получатель из поля `recipientId`. Пустой или неположительный `recipientId` даёт `400 invalid_recipient`.

`FriendRequestsModule.send` в одной транзакции проверяет условия по порядку ТЗ 3.1:

| Шаг | Условие | Ответ |
| --- | --- | --- |
| 1 | заявка самому себе | `400 self_request` |
| 2 | получателя нет в `users` | `404 recipient_not_found` |
| 3 | уже друзья, `Friendships.exists` | `409 already_friends` |
| 4 | открытая заявка в ту же сторону уже есть | `200` с ID существующей заявки (сценарий 13) |
| 5 | открытая встречная заявка | `409 counter_request_pending` (сценарий 8) |
| 6 | всё в порядке | вставка в `friend_requests`, `200 pending` |

Вставку делает `FriendRequestRepository.insert`. Статус по умолчанию в таблице `pending`, ID выдаёт `GENERATED ALWAYS AS IDENTITY`. После вставки `FriendRequestsModule.send` ещё раз проверяет дружбу. Если получатель успел принять прежнюю заявку, транзакция откатывает новую запись и возвращает `409 already_friends`.

Уникальный частичный индекс `friend_requests_one_pending_per_pair` по `(LEAST(sender_id, recipient_id), GREATEST(sender_id, recipient_id)) WHERE status = 'pending'` не даёт паре иметь больше одной открытой заявки, в какую бы сторону она ни шла. Если две транзакции всё же сталкиваются на этом индексе, `FriendRequestsModule.create` повторяет отправку в новой транзакции, до 3 попыток, и повтор уже видит заявку соседа.

## Запросы и ответы

```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests -H 'X-User-Id: 2' \
    -H 'Content-Type: application/json' -d '{"recipientId":3}'
200 {"id":1,"status":"pending"}
```

После запроса в `friend_requests` одна строка: №1 от U2 к U3, `pending`. В `friendships` пусто. Полный прогон: [docs/scenarios.md, сценарий 4](../scenarios.md#4-отправка-заявки).

## Чем доказано

- [`AcceptanceTest.s04_sendRequest`](../../src/test/java/ru/hackathon/friends/acceptance/AcceptanceTest.java#L122) проверяет сценарий целиком через HTTP.
- `SendDuringAcceptTest.repeatCannotOpenAnotherRequestForFriends` проверяет повторную отправку во время принятия заявки.
- `FriendRequestsApiTest.sendCreatesPendingRequest`: ответ и строка заявки в базе.
- `FriendRequestsApiTest.selfRequestIsRejected`, `unknownRecipientIsRejected`, `friendsCannotSendRequest`, `invalidRecipientIsRejected`: ошибочные ситуации ТЗ 3.1.
- `FriendRequestsApiTest.requiresUser`: без `X-User-Id` ответ `401`.
- `PostgresTest.bothDirectionsShareThePendingRequestConstraint`: индекс одной открытой заявки на пару.
- `FriendRequestsConcurrencyTest.simultaneousRepeatsReturnSameId`: 10 одновременных отправок получают один ID, в базе одна заявка.
- `scripts/scenarios.sh`, сценарий 4.

## Частые вопросы

**Зачем индекс, если код и так проверяет открытые заявки?** Проверка в коде и вставка разделены во времени. Две одновременные отправки могут обе пройти проверку, а индекс пропустит только одну. Индекс страхует на уровне базы, а повтор в `create` превращает столкновение в обычный ответ.

**Почему статус `pending` по умолчанию, а не из запроса?** Клиент не выбирает статус. Статус меняет только решение получателя (сценарии 6 и 7) или отмена заявки отправителем.
