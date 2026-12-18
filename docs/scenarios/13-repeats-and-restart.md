# Сценарий 13. Повторные операции и сохранение данных

## Что проверяет

Повторная отправка открытой заявки возвращает тот же ID. Повторное принятие не создаёт вторую дружбу. После перезапуска приложения коды, заявки, приглашения и дружба на месте.

## Зачем

В сети запросы повторяются: клиент не дождался ответа и отправил снова. Повтор не должен плодить записи (рекомендации ТЗ, раздел 6). Перезапуск проверяет, что данные живут в базе, а не в памяти процесса (рекомендации ТЗ, раздел 8): после обновления сервиса пользователи не должны терять друзей и приглашения.

## Как работает

**Повторная отправка.** `FriendRequestsModule.send` перед вставкой ищет открытую заявку в ту же сторону через `FriendRequestRepository.findPendingId`. Нашёл, значит отвечает `200` с её ID и статусом `pending`, новой строки нет (ТЗ 3.1).

**Повторное принятие.** `DecisionRules.apply` сравнивает текущий статус с целевым. Заявка уже `accepted`, поэтому результат `Outcome(accepted, changed = false)`. `DecisionsModule.decide` при `changed = false` не пишет статус и не вызывает `Friendships.create`. Ответ `200 accepted` (ТЗ 3.3). Даже если бы `create` вызвали, `ON CONFLICT DO NOTHING` и первичный ключ пары не дали бы второй строки.

**Перезапуск.** Все данные хранятся в PostgreSQL, в процессе приложения ничего не кэшируется. При старте `Main` вызывает `Migrations.apply`: уже применённые версии записаны в таблице `schema_migrations`, поэтому при повторном старте схема не пересоздаётся и данные не трогаются. Миграции идут под `pg_advisory_xact_lock`, блокировкой PostgreSQL по числовому ключу, которая снимается в конце транзакции. Два экземпляра приложения не применят миграции одновременно. Коды не перегенерируются: они лежат в `users.referral_code` с момента регистрации.

## Запросы и ответы

```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests -H 'X-User-Id: 2' \
    -H 'Content-Type: application/json' -d '{"recipientId":3}'
200 {"id":1,"status":"pending"}
$ curl -s -X POST http://127.0.0.1:8080/friend-requests -H 'X-User-Id: 2' \
    -H 'Content-Type: application/json' -d '{"recipientId":3}'
200 {"id":1,"status":"pending"}
$ curl -s -X POST http://127.0.0.1:8080/friend-requests/1/accept -H 'X-User-Id: 3'
200 {"id":1,"status":"accepted"}
$ curl -s -X POST http://127.0.0.1:8080/friend-requests/1/accept -H 'X-User-Id: 3'
200 {"id":1,"status":"accepted"}
```

Здесь приложение перезапускается, база остаётся.

```
$ curl -s http://127.0.0.1:8080/me/referral-code -H 'X-User-Id: 1'
200 {"referralCode":"DEMO0001"}
$ curl -s http://127.0.0.1:8080/friends -H 'X-User-Id: 2'
200 {"items":[{"id":3,"login":"user3"}]}
$ curl -s http://127.0.0.1:8080/me/referrals -H 'X-User-Id: 1'
200 {"items":[{"id":6,"login":"user6"}],"count":1}
```

Полный прогон, включая открытую заявку U4 → U5, которая тоже переживает перезапуск: [docs/scenarios.md, сценарий 13](../scenarios.md#13-повторные-операции-и-сохранение-данных).

## Чем доказано

- [`AcceptanceTest.s13_repeatsAndRestart`](../../src/test/java/ru/hackathon/friends/acceptance/AcceptanceTest.java#L312) проверяет сценарий целиком через HTTP.
- `FriendRequestsApiTest.repeatReturnsSameId`: повторная отправка, тот же ID, одна строка.
- `DecisionsApiTest.repeatAcceptKeepsOneFriendship`: повторное принятие, одна строка в `friendships`.
- `FriendshipsTest.createTwiceKeepsOneRow`: двойная вставка пары.
- `PersistenceTest.dataSurvivesRestart`: после перезапуска приложения пользователь и его код на месте, миграции повторно не применяются.
- `PostgresTest.secondStartupKeepsTheUserAndEnablesProtectedRequests`: повторный запуск миграций сохраняет пользователя, и он проходит проверку `X-User-Id`.
- `scripts/scenarios.sh`, сценарий 13: скрипт просит перезапустить приложение и проверяет данные после этого.

## Частые вопросы

**Что если две одинаковые заявки придут одновременно?** Обе могут не найти открытую заявку, но вставить вторую не даст индекс `friend_requests_one_pending_per_pair`. Проигравшая транзакция повторяется и находит заявку соседа (сценарий 4).

**Где хранятся данные между перезапусками?** В PostgreSQL. В `compose.yaml` база запускается с постоянным томом, поэтому данные переживают и перезапуск приложения, и перезапуск контейнера базы.
