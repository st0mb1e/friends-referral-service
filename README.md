# Сервис друзей и реферальных приглашений

HTTP-сервис на Java и PostgreSQL. При регистрации пользователь получает постоянный код и может указать, кто его пригласил. Дружба возникает только после принятия заявки. Удаление друга сохраняет историю заявок и приглашений.

[Запуск](#локальный-запуск) · [API](#api) · [Ошибки](#ошибки) · [Архитектура](#архитектура) · [Результаты проверок](docs/testing.md) · [Протокол запросов](docs/scenarios.md) · [Карточки сценариев](docs/scenarios/README.md)

## Авторы

| Участник | GitHub |
| --- | --- |
| Владислав Ярцев | [@st0mb1e](https://github.com/st0mb1e) |
| Дмитрий Федорино | [@dfedorino](https://github.com/dfedorino) |
| Алексей Голощапов | [@cd9cc](https://github.com/cd9cc) |
| Александра Громкова | [@Sasha-meow](https://github.com/Sasha-meow) |
| Антон Корниенко | [@qpkq](https://github.com/qpkq) |
| Михаил Солонский | [@soul0nsky](https://github.com/soul0nsky) |

## Локальный запуск

Понадобятся JDK 17 или новее, Maven, Docker Compose, Bash и curl. Команды выполняются из корня репозитория. Для первого запуска нужны свободные порты `55432` и `8080`. Пример рассчитан на стандартные настройки.

**Терминал 1. Сборка и запуск**

```bash
docker compose up -d --wait db
scripts/verify.sh
java -jar target/friends-referral-service.jar
```

Скрипт [verify.sh](scripts/verify.sh) задаёт адрес тестовой базы, запускает `mvn -B verify` и проверяет отчёты Surefire. Он завершается с ошибкой при пропусках тестов или отсутствии любого из 13 приёмочных сценариев. Сервис при запуске сам применяет [миграции](#схема-postgresql).

**Терминал 2. Доступность и проверка**

```bash
curl -i http://127.0.0.1:8080/health
# 200 {"status":"ok"}
```

> **Только для демонстрационной базы.** Команда `scripts/reset.sh` очищает таблицы `friendships`, `friend_requests`, `referrals`, `users` и сбрасывает счётчики ID. Скрипт сценариев вызывает её перед каждым сценарием. Приложение и скрипт должны работать с одной и той же демонстрационной базой.

```bash
scripts/scenarios.sh
```

В сценарии 13 нужно остановить Java в первом терминале сочетанием Ctrl+C и снова выполнить `java -jar target/friends-referral-service.jar` с той же базой. После запуска сервиса во втором терминале нужно нажать Enter. Ожидаемый итог полного прогона показан ниже.

```text
OK 13/13
доп. 3/3
```

Для остановки сервиса достаточно Ctrl+C. Команда `docker compose down` останавливает PostgreSQL и сохраняет том `pgdata`.

### Настройки

| Переменная | По умолчанию | Назначение |
| --- | --- | --- |
| `HTTP_HOST` | `127.0.0.1` | Адрес HTTP-сервера |
| `HTTP_PORT` | `8080` | Порт HTTP-сервера |
| `DB_URL` | `jdbc:postgresql://127.0.0.1:55432/friends` | Подключение приложения к PostgreSQL |
| `DB_USER`, `DB_PASSWORD` | `friends`, `friends` | Учётные данные локального PostgreSQL |
| `BASE` | `http://127.0.0.1:8080` | Адрес приложения для `scripts/scenarios.sh` |
| `TEST_DB_URL`, `TEST_DB_USER`, `TEST_DB_PASSWORD` | [Настройки тестов](docs/testing.md) | Отдельное подключение JUnit |

При смене `HTTP_PORT` меняется и адрес для проверок, например `BASE=http://127.0.0.1:8081 scripts/scenarios.sh`. Внешней БД нужны права на создание таблиц для приложения и временных схем для тестов. Если задан `DB_URL`, скрипты сброса и сценариев используют локальный `psql` и адрес вида `jdbc:postgresql://host:port/database` без дополнительных параметров. Без `DB_URL` они вызывают `psql` через `docker compose exec -T db`.

### Тестовые данные

После запуска сервиса `scripts/reset.sh` выполняет [seed.sql](scripts/seed.sql) и выводит пять пользователей. Приглашений, дружеских пар и заявок у них пока нет.

| Пользователь | ID | Логин | Код |
| --- | --- | --- | --- |
| U1 | 1 | `user1` | `DEMO0001` |
| U2 | 2 | `user2` | `DEMO0002` |
| U3 | 3 | `user3` | `DEMO0003` |
| U4 | 4 | `user4` | `DEMO0004` |
| U5 | 5 | `user5` | `DEMO0005` |

## API

Публичны только `GET /health` и `POST /users`. Остальным маршрутам нужен один заголовок `X-User-Id` с положительным ID существующего пользователя. Сервис доверяет этому заголовку. JSON передаётся в UTF-8. Списки возвращаются в поле `items`, пустой список имеет вид `{"items":[]}`.

| Метод и путь | Входные данные и доступ | Результат |
| --- | --- | --- |
| `GET /health` | Без параметров | `200` при доступной БД, иначе `503` |
| `POST /users` | Обязательный `login`, необязательный `referralCode` или `?ref=` | `200`, поля `id`, `login`, `referralCode`, `inviterId` |
| `GET /me/referral-code` | Текущий пользователь | `200`, постоянный `referralCode` |
| `GET /me/referrals` | Пригласивший | `200`, список `id` и `login` приглашённых, число `count` |
| `POST /friend-requests` | Отправитель, в JSON положительный `recipientId` | `200`, ID заявки и `pending` |
| `GET /friend-requests/incoming` | Получатель | `200`, только открытые заявки с полями `id`, `senderId`, `status` |
| `GET /friend-requests/outgoing` | Отправитель | `200`, все свои заявки с полями `id`, `recipientId`, `status` |
| `POST /friend-requests/{requestId}/accept` | Получатель, без тела | `200`, ID заявки и `accepted` |
| `POST /friend-requests/{requestId}/reject` | Получатель, без тела | `200`, ID заявки и `rejected` |
| `POST /friend-requests/{requestId}/cancel` | Отправитель, без тела | `200`, ID заявки и `cancelled` |
| `GET /friends` | Участник дружбы | `200`, список друзей с полями `id` и `login` |
| `DELETE /friends/{friendId}` | Любая сторона пары, ID другого пользователя | `204` без тела, в том числе при отсутствии пары |

### Примеры запросов и ответов

Команды выполняются по порядку после **одного сброса демонстрационной базы**. При отдельном запуске вместо номеров из примера нужны ID из фактических ответов. В комментариях `<код>` обозначает случайный персональный код из восьми символов `A–Z` и `0–9`.

```bash
scripts/reset.sh
BASE=http://127.0.0.1:8080

curl -sS "$BASE/health"
# 200 {"status":"ok"}

curl -sS "$BASE/users" -H 'Content-Type: application/json' -d '{"login":"user6"}'
# 200 {"id":6,"login":"user6","referralCode":"<код>","inviterId":null}

curl -sS "$BASE/users?ref=demo0001" -H 'Content-Type: application/json' -d '{"login":"user7"}'
# 200 {"id":7,"login":"user7","referralCode":"<код>","inviterId":1}

curl -sS "$BASE/users" -H 'Content-Type: application/json' -d '{"login":"user8","referralCode":"DEMO0002"}'
# 200 {"id":8,"login":"user8","referralCode":"<код>","inviterId":2}

curl -sS "$BASE/me/referral-code" -H 'X-User-Id: 1'
# 200 {"referralCode":"DEMO0001"}

curl -sS "$BASE/me/referrals" -H 'X-User-Id: 1'
# 200 {"items":[{"id":7,"login":"user7"}],"count":1}

curl -sS "$BASE/friend-requests" -H 'X-User-Id: 2' -H 'Content-Type: application/json' -d '{"recipientId":3}'
# 200 {"id":1,"status":"pending"}

curl -sS "$BASE/friend-requests/incoming" -H 'X-User-Id: 3'
# 200 {"items":[{"id":1,"senderId":2,"status":"pending"}]}

curl -sS -X POST "$BASE/friend-requests/1/accept" -H 'X-User-Id: 3'
# 200 {"id":1,"status":"accepted"}

curl -sS "$BASE/friends" -H 'X-User-Id: 2'
# 200 {"items":[{"id":3,"login":"user3"}]}

curl -sS -i -X DELETE "$BASE/friends/3" -H 'X-User-Id: 2'
# 204

curl -sS "$BASE/friend-requests" -H 'X-User-Id: 2' -H 'Content-Type: application/json' -d '{"recipientId":3}'
# 200 {"id":2,"status":"pending"}

curl -sS -X POST "$BASE/friend-requests/2/reject" -H 'X-User-Id: 3'
# 200 {"id":2,"status":"rejected"}

curl -sS "$BASE/friend-requests" -H 'X-User-Id: 2' -H 'Content-Type: application/json' -d '{"recipientId":3}'
# 200 {"id":3,"status":"pending"}

curl -sS -X POST "$BASE/friend-requests/3/cancel" -H 'X-User-Id: 2'
# 200 {"id":3,"status":"cancelled"}

curl -sS "$BASE/friend-requests/outgoing" -H 'X-User-Id: 2'
# 200 {"items":[{"id":1,"recipientId":3,"status":"accepted"},{"id":2,"recipientId":3,"status":"rejected"},{"id":3,"recipientId":3,"status":"cancelled"}]}
```

### Регистрация и приглашения

Логин уникален, не может состоять только из пробелов и ограничен 64 символами. Сервис убирает пробелы по краям и не меняет регистр. При отсутствии кода или при `referralCode: null` пользователь регистрируется без приглашения, если в ссылке тоже нет `ref`.

Код можно передать в теле или в ссылке `POST /users?ref=DEMO0001`. Для сравнения убираются пробелы по краям и используется верхний регистр. При наличии обоих значений они должны совпасть. Пустая строка считается неизвестным кодом.

Сервис создаёт пользователя и записывает приглашение в одной транзакции. При неизвестном коде обеих записей в базе не будет. Занятый логин проверяется до поиска пригласившего. При совпадении нового персонального кода с уже выданным выполняется повторная генерация, всего до пяти попыток.

### Заявки и дружба

При отправке заявки после проверки формата `recipientId` действуют следующие правила по порядку.

1. Заявка самому себе возвращает `400 self_request`.
2. Если получателя нет, возвращается `404 recipient_not_found`.
3. Для друзей возвращается `409 already_friends`.
4. Повтор в том же направлении возвращает `200` и ID существующей открытой заявки.
5. Встречная заявка при открытой исходной возвращает `409 counter_request_pending`.
6. В остальных случаях создаётся `pending`. После вставки сервис повторно проверяет дружбу. Если прежнюю заявку за это время приняли, вставка откатывается с `409 already_friends`.

Уникальный индекс ограничивает число открытых заявок для пары в обоих направлениях. При конфликте на этом индексе сервис повторяет отправку в новой транзакции, всего до трёх попыток.

```mermaid
stateDiagram-v2
    [*] --> pending
    pending --> accepted: accept
    pending --> rejected: reject
    pending --> cancelled: cancel
```

Для решения заявка читается с блокировкой `SELECT … FOR UPDATE`. Если записи нет, ответ будет `404`. Права проверяются до проверки статуса. Чужое действие возвращает `403`. Таблица показывает ответы для пользователей, у которых есть право на действие.

| Текущий статус | `accept` от получателя | `reject` от получателя | `cancel` от отправителя |
| --- | --- | --- | --- |
| `pending` | `200 accepted`, создаётся дружба | `200 rejected` | `200 cancelled` |
| `accepted` | `200 accepted` без изменений | `409` | `409` |
| `rejected` | `409` | `200 rejected` без изменений | `409` |
| `cancelled` | `409` | `409` | `200 cancelled` без изменений |

При принятии заявки новый статус и дружба записываются в одной транзакции. После отказа или отмены можно отправить новую заявку. Удаление друга действует для обеих сторон. Повторное принятие старой заявки после удаления дружбу не восстанавливает.

## Ошибки

Ответ содержит машинный код `code` и текст `message`. Например, для попытки отправить заявку самому себе возвращается `400`.

```json
{"code":"self_request","message":"Нельзя отправить заявку самому себе"}
```

| HTTP | `code` | `message` | Условие |
| --- | --- | --- | --- |
| 400 | `invalid_json` | Тело запроса содержит некорректный JSON | Пустое тело, `null` вместо объекта, лишнее поле, неверный формат или тип, лишние данные после JSON |
| 400 | `invalid_json` | Размер тела запроса превышает 64 КиБ | Превышен лимит тела при разборе JSON |
| 400 | `invalid_id` | Ожидается положительный ID в параметре `requestId` | Некорректный ID заявки в пути |
| 400 | `invalid_id` | Ожидается положительный ID в параметре `friendId` | Некорректный ID друга в пути |
| 400 | `invalid_login` | Логин должен быть непустой строкой не длиннее 64 символов | Логин отсутствует, пуст, содержит только пробелы или превышает лимит |
| 400 | `conflicting_referral_code` | Код приглашения в ссылке и в теле запроса различается | Коды не совпали после нормализации |
| 400 | `unknown_referral_code` | Код приглашения не найден | Код не принадлежит ни одному пользователю |
| 400 | `invalid_recipient` | Укажите положительный recipientId | `recipientId` отсутствует, равен `null` или меньше единицы |
| 400 | `self_request` | Нельзя отправить заявку самому себе | Отправитель совпадает с получателем |
| 400 | `self_friend` | Нельзя удалить из друзей самого себя | В пути передан собственный ID |
| 401 | `invalid_user_id` | Укажите ID существующего пользователя в X-User-Id | Заголовок отсутствует, повторяется, имеет неверный формат или указывает на неизвестного пользователя |
| 403 | `not_request_recipient` | Принять или отклонить заявку может только её получатель | Решение пытается принять другой пользователь |
| 403 | `not_request_sender` | Отменить заявку может только её отправитель | Отмену запрашивает другой пользователь |
| 404 | `route_not_found` | Маршрут не найден | Путь не зарегистрирован |
| 404 | `recipient_not_found` | Получатель не найден | Положительный ID получателя отсутствует в базе |
| 404 | `request_not_found` | Заявка не найдена | Заявки с указанным ID нет |
| 405 | `method_not_allowed` | Метод HTTP недоступен для этого маршрута | Метод не поддерживается, доступные методы указаны в заголовке `Allow` |
| 409 | `login_taken` | Логин уже занят | Повторная регистрация, в том числе со своим кодом |
| 409 | `already_friends` | Вы уже друзья | Между участниками уже есть дружба |
| 409 | `counter_request_pending` | Этот пользователь уже отправил вам заявку: примите или отклоните её | Открыта заявка в другую сторону |
| 409 | `decision_conflict` | Решение по заявке уже принято, изменить его нельзя | Попытка сменить итоговый статус |
| 409 | `decision_conflict` | Заявка отменена отправителем, решение по ней принять нельзя | Попытка принять или отклонить отменённую заявку |
| 500 | `internal_error` | Внутренняя ошибка сервиса | Непредвиденная ошибка обработчика. Подробности остаются в журнале |
| 503 | `database_unavailable` | База данных недоступна | Проверка `/health` не смогла подтвердить соединение с PostgreSQL |

## Архитектура

`Main` применяет миграции и запускает JDK `HttpServer`. [App.configure](src/main/java/ru/hackathon/friends/App.java) регистрирует `/health` и пять модулей. `Router` выбирает маршрут, проверяет пользователя через `UserLookup` и приводит ошибки к общему формату. Для JSON используется Jackson. Класс `Transactions` управляет фиксацией и откатом JDBC-транзакций.

```mermaid
flowchart LR
    Client["HTTP-клиент"] --> HTTP["JDK HttpServer · Router"]
    HTTP --> Identity["UserLookup · X-User-Id"]
    HTTP --> Domain["Пользователи · рефералы · заявки · дружба"]
    Domain --> Tx["Transactions · JDBC"]
    Identity --> DB[("PostgreSQL 17")]
    Tx --> DB
    Boot["Main · Migrations"] --> DB
```

| Пакет | Маршруты | Что записывает |
| --- | --- | --- |
| `users` | `POST /users`, `GET /me/referral-code` | Пользователей в `users` |
| `referrals` | `GET /me/referrals`, привязка кода при регистрации | Приглашения в `referrals` на соединении регистрации |
| `requests` | `POST /friend-requests`, входящие и исходящие заявки | Новые строки `friend_requests` |
| `decisions` | `accept`, `reject`, `cancel` | Статус в `friend_requests`, при принятии вызывает `Friendships.create` |
| `friendships` | `GET /friends`, `DELETE /friends/{friendId}` | Создание и удаление пары в `friendships` |

### Схема PostgreSQL

```mermaid
erDiagram
    USERS ||--o{ REFERRALS : invites
    USERS ||--o| REFERRALS : is_invited
    USERS ||--o{ FRIEND_REQUESTS : sends
    USERS ||--o{ FRIEND_REQUESTS : receives
    USERS ||--o{ FRIENDSHIPS : lower_id
    USERS ||--o{ FRIENDSHIPS : higher_id
```

[Миграции](src/main/resources/db/migration) применяются в порядке из [Migrations.FILES](src/main/java/ru/hackathon/friends/db/Migrations.java). Таблица `schema_migrations` хранит применённые версии. Транзакционная блокировка PostgreSQL исключает параллельное применение миграций при старте нескольких экземпляров.

| Файл | Что меняется |
| --- | --- |
| `V001__users.sql` | Таблица `users`, уникальные логин и персональный код, проверка формата кода |
| `V002__referrals.sql` | Первичный ключ `invitee_id` допускает одного пригласившего. Самоприглашение запрещено |
| `V003__friend_requests.sql` | История заявок, индекс входящих и частичный уникальный индекс на одну открытую заявку для пары |
| `V004__friendships.sql` | Одна строка на пару, составной ключ и условие `user_low_id < user_high_id` |
| `V005__friend_request_cancelled.sql` | Ограничение на статус заявки дополнено значением `cancelled` |

## Проверки

- [Команды, результаты и ограничения](docs/testing.md) содержат связь каждого сценария с тестами JUnit.
- [Протокол](docs/scenarios.md) содержит запросы curl, ответы сервиса и проверки PostgreSQL. Его обновляет `scripts/scenarios.sh --markdown`.
- [Карточки сценариев](docs/scenarios/README.md) объясняют устройство каждой проверки и приводят примеры ответов.

Команда `scripts/scenarios.sh --no-restart` пропускает остановку Java и повторяет чтение данных в том же процессе. Флаг `--no-extra` ограничивает прогон 13 обязательными сценариями. Оба режима по-прежнему очищают демонстрационную базу.
