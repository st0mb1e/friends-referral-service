# Сценарий 14. Просмотр исходящих заявок

## Что проверяет

U2 отправляет заявки U3 и U4. U4 отклоняет свою. У U2 в исходящих остаются обе заявки в порядке отправки. У U3 исходящих нет.

## Зачем

Отправитель должен видеть судьбу заявки и после решения получателя. Входящая заявка не должна попасть в историю отправки у получателя.

## Как работает

Обработчик `FriendRequestsModule.outgoing` получает ID отправителя из `X-User-Id`. Метод `FriendRequestRepository.listOutgoing` читает строки `friend_requests` по `sender_id` и сортирует их по ID заявки. Фильтра по статусу нет. В ответе у каждой заявки указаны её ID, ID получателя и статус.

## Запросы и ответы

```
$ curl -s -X GET http://127.0.0.1:8080/friend-requests/outgoing -H 'X-User-Id: 2'
200 {"items":[{"id":1,"recipientId":3,"status":"pending"},{"id":2,"recipientId":4,"status":"rejected"}]}

$ curl -s -X GET http://127.0.0.1:8080/friend-requests/outgoing -H 'X-User-Id: 3'
200 {"items":[]}
```

[Подготовка данных и содержимое базы](../scenarios.md#14-просмотр-исходящих-заявок).

## Чем доказано

- `OutgoingRequestsApiTest.listsAllStatusesInOrder` проверяет статусы и порядок элементов.
- `OutgoingRequestsApiTest.showsOnlyOwnRequests` проверяет отбор по отправителю.
- `OutgoingRequestsApiTest.emptyForNewUser` проверяет пустой список.
- `scripts/scenarios.sh` воспроизводит отправку и отказ через HTTP в сценарии 14.

## Частые вопросы

**Почему у U3 пустой список?** U3 получил заявку. До принятия, отклонения или отмены она видна ему по `GET /friend-requests/incoming`.
