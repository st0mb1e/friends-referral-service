# Сценарий 16. Одновременные запросы

## Что проверяет

U2 и U3 одновременно отправляют друг другу заявки. Один запрос получает `200 pending`, второй получает `409 counter_request_pending`. В базе одна открытая заявка. Её ID и направление совпадают с успешным запросом. Дружбы нет.

## Зачем

Оба запроса могут проверить пару до того, как один из них запишет заявку. Две открытые заявки привели бы к двум независимым решениям по одной паре.

## Как работает

Уникальный индекс `friend_requests_one_pending_per_pair` упорядочивает два ID через `LEAST` и `GREATEST` и охватывает только `pending`. При конфликте на этом индексе `FriendRequestsModule.create` повторяет отправку в новой транзакции, всего до трёх попыток. Когда встречная заявка уже видна, `FriendRequestsModule.send` возвращает `409 counter_request_pending`. При повторе в ту же сторону вернулся бы прежний ID с `200`.

## Запросы и ответы

```bash
curl -s -X POST http://127.0.0.1:8080/friend-requests -H 'X-User-Id: 2' -H 'Content-Type: application/json' -d '{"recipientId":3}' &
curl -s -X POST http://127.0.0.1:8080/friend-requests -H 'X-User-Id: 3' -H 'Content-Type: application/json' -d '{"recipientId":2}' &
wait
```

[Оба ответа и проверка в PostgreSQL](../scenarios.md#16-одновременные-запросы). Скрипт сохраняет ответы раздельно, сверяет ID и направление с базой и выводит отправителя для каждого ответа в терминал.

## Чем доказано

- `FriendRequestsConcurrencyTest.simultaneousCounterRequestsLeaveOnePending` проверяет 20 раундов встречной отправки.
- `FriendRequestsConcurrencyTest.simultaneousRepeatsReturnSameId` проверяет десять одновременных запросов в одном направлении.
- `SendDuringAcceptTest.repeatCannotOpenAnotherRequestForFriends` проверяет отправку в момент принятия прежней заявки.
- `scripts/scenarios.sh` запускает два процесса curl и дожидается обоих в сценарии 16.

## Частые вопросы

**Должен ли первый ответ приходить U2?** Нет. Результат определяется порядком записи в базу. Любое из направлений может получить `200`.
