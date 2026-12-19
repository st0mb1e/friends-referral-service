# Сценарий 5. Получение входящих заявок

## Что проверяет

После заявки от U2 пользователь U3 видит одну входящую заявку со статусом `pending`. У U2 входящих заявок нет.

## Зачем

Получатель должен знать, кто ждёт его решения, иначе принять или отклонить заявку нечем (ТЗ 3.2). Вторая половина сценария проверяет права: отправитель не видит свою заявку как входящую, и никто не видит чужие входящие.

## Как работает

Маршрут `GET /friend-requests/incoming` защищённый. Чьи заявки показать, определяется только по `X-User-Id`: параметра с ID владельца списка у маршрута нет, поэтому запросить чужие входящие нельзя в принципе.

`FriendRequestRepository.listIncoming` выполняет:

```sql
SELECT id, sender_id, status FROM friend_requests
WHERE recipient_id = ? AND status = 'pending'
ORDER BY id
```

Принятые, отклонённые и отменённые заявки в список не попадают: ждут решения только открытые. Запрос обслуживает частичный индекс `friend_requests_incoming_pending` по `(recipient_id, id) WHERE status = 'pending'`.

Ответ оборачивается в `{"items": [...]}`, у каждой заявки ID, `senderId` и статус, как требует ТЗ 3.2.

## Запросы и ответы

```
$ curl -s http://127.0.0.1:8080/friend-requests/incoming -H 'X-User-Id: 3'
200 {"items":[{"id":1,"senderId":2,"status":"pending"}]}
$ curl -s http://127.0.0.1:8080/friend-requests/incoming -H 'X-User-Id: 2'
200 {"items":[]}
```

Полный прогон с подготовкой заявки: [docs/scenarios.md, сценарий 5](../scenarios.md#5-получение-входящих-заявок).

## Чем доказано

- [`AcceptanceTest.s05_incomingRequests`](../../src/test/java/ru/hackathon/friends/acceptance/AcceptanceTest.java#L141) проверяет сценарий целиком через HTTP.
- `FriendRequestsApiTest.incomingShowsOnlyRecipientsPending`: получатель видит заявку, отправитель нет.
- `FriendRequestsApiTest.incomingHidesClosedRequests`: закрытые заявки из списка уходят.
- `FriendRequestsApiTest.requiresUser`: без `X-User-Id` ответ `401`.
- `scripts/scenarios.sh`, сценарий 5.

## Частые вопросы

**Почему отклонённые заявки не видны получателю?** По ТЗ 3.2 список нужен для заявок, ожидающих решения. История решений хранится в той же таблице, строки не удаляются, но во входящих её нет.

**Как U3 узнаёт ID заявки, чтобы её принять?** Из этого списка: поле `id` и есть ID для `POST /friend-requests/{id}/accept`.
