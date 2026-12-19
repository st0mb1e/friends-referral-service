# Проверочные сценарии

В протоколе собраны запросы, ответы и результаты проверок в PostgreSQL. Первые 13 сценариев соответствуют разделу 6.2 ТЗ.
Сценарии 14–16 проверяют дополнительные задания из раздела 6.3.

После [запуска сервиса](../README.md) команда `scripts/scenarios.sh --markdown` повторяет прогон и обновляет этот файл. Для проверки без записи достаточно убрать `--markdown`.

Перед каждым сценарием база сбрасывается к пяти пользователям из ТЗ, их ID совпадают с номерами. Новый пользователь user6 получает ID 6. Его код случайный, поэтому в файле он заменён на `<8 символов>`.

| Пользователь ТЗ | ID | Логин | Код |
| --- | --- | --- | --- |
| U1 | 1 | user1 | DEMO0001 |
| U2 | 2 | user2 | DEMO0002 |
| U3 | 3 | user3 | DEMO0003 |
| U4 | 4 | user4 | DEMO0004 |
| U5 | 5 | user5 | DEMO0005 |

## 1. Получение реферального кода

U1 получает свой код, повторный запрос возвращает тот же код и 200.


```
$ curl -s -X GET http://127.0.0.1:8080/me/referral-code -H 'X-User-Id: 1'
200 {"referralCode":"DEMO0001"}
```

- код U1: `DEMO0001`

```
$ curl -s -X GET http://127.0.0.1:8080/me/referral-code -H 'X-User-Id: 1'
200 {"referralCode":"DEMO0001"}
```

- код U1 при повторе: `DEMO0001`

В базе 5 пользователей, приглашений нет, заявок нет, друзей нет.

## 2. Регистрация по действительному коду

user6 регистрируется по коду DEMO0001. Появляются U6 и запись о том, что его пригласил U1. У U1 один приглашённый, списки друзей у обоих пустые.


```
$ curl -s -X POST http://127.0.0.1:8080/users -H 'Content-Type: application/json' -d '{"login":"user6","referralCode":"DEMO0001"}'
200 {"id":6,"login":"user6","referralCode":"<8 символов>","inviterId":1}
```

- ID нового пользователя: `6`
- inviterId: `1`
- кто пригласил U6 по базе: `1`

```
$ curl -s -X GET http://127.0.0.1:8080/me/referrals -H 'X-User-Id: 1'
200 {"items":[{"id":6,"login":"user6"}],"count":1}
```

- приглашённых у U1: `1`

```
$ curl -s -X GET http://127.0.0.1:8080/friends -H 'X-User-Id: 1'
200 {"items":[]}
```

- друзья U1: `{"items":[]}`

```
$ curl -s -X GET http://127.0.0.1:8080/friends -H 'X-User-Id: 6'
200 {"items":[]}
```

- друзья U6: `{"items":[]}`

В базе 6 пользователей, U1 пригласил U6, заявок нет, друзей нет.

## 3. Регистрация с неизвестным кодом

Код ZZZZ9999 даёт 400, пользователь не создаётся, число приглашённых не меняется.


```
$ curl -s -X POST http://127.0.0.1:8080/users -H 'Content-Type: application/json' -d '{"login":"user6","referralCode":"ZZZZ9999"}'
400 {"code":"unknown_referral_code","message":"Код приглашения не найден"}
```

- код ошибки: `unknown_referral_code`
- пользователей в базе: `5`
- приглашений в базе: `0`

```
$ curl -s -X GET http://127.0.0.1:8080/me/referrals -H 'X-User-Id: 1'
200 {"items":[],"count":0}
```

- приглашённых у U1: `0`

В базе 5 пользователей, приглашений нет, заявок нет, друзей нет.

## 4. Отправка заявки

U2 отправляет заявку U3 и получает 200 и статус pending. В базе одна открытая заявка, дружбы нет.


```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests -H 'X-User-Id: 2' -H 'Content-Type: application/json' -d '{"recipientId":3}'
200 {"id":1,"status":"pending"}
```

- статус заявки: `pending`
- открытых заявок в базе: `1`
- дружеских пар в базе: `0`

В базе 5 пользователей, приглашений нет, заявки: №1 от U2 к U3 (pending), друзей нет.

## 5. Получение входящих заявок

После заявки от U2 к U3 у U3 одна входящая заявка в статусе pending, у U2 входящих нет.


```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests -H 'X-User-Id: 2' -H 'Content-Type: application/json' -d '{"recipientId":3}'
200 {"id":1,"status":"pending"}
```


```
$ curl -s -X GET http://127.0.0.1:8080/friend-requests/incoming -H 'X-User-Id: 3'
200 {"items":[{"id":1,"senderId":2,"status":"pending"}]}
```

- входящие U3: `{"items":[{"id":1,"senderId":2,"status":"pending"}]}`

```
$ curl -s -X GET http://127.0.0.1:8080/friend-requests/incoming -H 'X-User-Id: 2'
200 {"items":[]}
```

- входящие U2: `{"items":[]}`

В базе 5 пользователей, приглашений нет, заявки: №1 от U2 к U3 (pending), друзей нет.

## 6. Принятие заявки

U3 принимает открытую заявку от U2 и получает 200 и статус accepted. Оба видят друг друга в списке друзей по одному разу.


```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests -H 'X-User-Id: 2' -H 'Content-Type: application/json' -d '{"recipientId":3}'
200 {"id":1,"status":"pending"}
```


```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests/1/accept -H 'X-User-Id: 3'
200 {"id":1,"status":"accepted"}
```

- статус заявки: `accepted`

```
$ curl -s -X GET http://127.0.0.1:8080/friends -H 'X-User-Id: 2'
200 {"items":[{"id":3,"login":"user3"}]}
```

- друзья U2: `{"items":[{"id":3,"login":"user3"}]}`

```
$ curl -s -X GET http://127.0.0.1:8080/friends -H 'X-User-Id: 3'
200 {"items":[{"id":2,"login":"user2"}]}
```

- друзья U3: `{"items":[{"id":2,"login":"user2"}]}`
- пар U2 и U3 в таблице дружбы: `1`

В базе 5 пользователей, приглашений нет, заявки: №1 от U2 к U3 (accepted), дружат U2 и U3.

## 7. Отклонение заявки

U3 отклоняет открытую заявку от U2 и получает 200 и статус rejected. Друзей у них нет, а U2 может отправить новую заявку.


```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests -H 'X-User-Id: 2' -H 'Content-Type: application/json' -d '{"recipientId":3}'
200 {"id":1,"status":"pending"}
```


```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests/1/reject -H 'X-User-Id: 3'
200 {"id":1,"status":"rejected"}
```

- статус заявки: `rejected`

```
$ curl -s -X GET http://127.0.0.1:8080/friends -H 'X-User-Id: 2'
200 {"items":[]}
```

- друзья U2: `{"items":[]}`

```
$ curl -s -X GET http://127.0.0.1:8080/friends -H 'X-User-Id: 3'
200 {"items":[]}
```

- друзья U3: `{"items":[]}`

```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests -H 'X-User-Id: 2' -H 'Content-Type: application/json' -d '{"recipientId":3}'
200 {"id":2,"status":"pending"}
```

- статус новой заявки: `pending`

В базе 5 пользователей, приглашений нет, заявки: №1 от U2 к U3 (rejected), №2 от U2 к U3 (pending), друзей нет.

## 8. Запрещённое действие и встречная заявка

U4 пытается принять заявку, которую U2 отправил U3, и получает 403. Пока эта заявка открыта, встречная заявка от U3 к U2 получает 409.


```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests -H 'X-User-Id: 2' -H 'Content-Type: application/json' -d '{"recipientId":3}'
200 {"id":1,"status":"pending"}
```


```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests/1/accept -H 'X-User-Id: 4'
403 {"code":"not_request_recipient","message":"Принять или отклонить заявку может только её получатель"}
```

- код ошибки: `not_request_recipient`

```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests -H 'X-User-Id: 3' -H 'Content-Type: application/json' -d '{"recipientId":2}'
409 {"code":"counter_request_pending","message":"Этот пользователь уже отправил вам заявку: примите или отклоните её"}
```

- код ошибки: `counter_request_pending`
- заявки в базе: `от U2 к U3, pending`
- дружеских пар в базе: `0`

В базе 5 пользователей, приглашений нет, заявки: №1 от U2 к U3 (pending), друзей нет.

## 9. Получение списка друзей

После принятия заявки U2 и U3 видят друг друга, повторный запрос возвращает то же.


```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests -H 'X-User-Id: 2' -H 'Content-Type: application/json' -d '{"recipientId":3}'
200 {"id":1,"status":"pending"}
```


```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests/1/accept -H 'X-User-Id: 3'
200 {"id":1,"status":"accepted"}
```


```
$ curl -s -X GET http://127.0.0.1:8080/friends -H 'X-User-Id: 2'
200 {"items":[{"id":3,"login":"user3"}]}
```

- друзья U2: `{"items":[{"id":3,"login":"user3"}]}`

```
$ curl -s -X GET http://127.0.0.1:8080/friends -H 'X-User-Id: 2'
200 {"items":[{"id":3,"login":"user3"}]}
```

- друзья U2 при повторе: `{"items":[{"id":3,"login":"user3"}]}`

```
$ curl -s -X GET http://127.0.0.1:8080/friends -H 'X-User-Id: 3'
200 {"items":[{"id":2,"login":"user2"}]}
```

- друзья U3: `{"items":[{"id":2,"login":"user2"}]}`

В базе 5 пользователей, приглашений нет, заявки: №1 от U2 к U3 (accepted), дружат U2 и U3.

## 10. Регистрация без кода

Новый пользователь получает ID и свой код, пригласившего нет. Повторная регистрация с тем же логином даёт 409.


```
$ curl -s -X POST http://127.0.0.1:8080/users -H 'Content-Type: application/json' -d '{"login":"user6"}'
200 {"id":6,"login":"user6","referralCode":"<8 символов>","inviterId":null}
```

- ID: `6`
- inviterId: `null`
- символов в коде (A-Z и 0-9): `8`

```
$ curl -s -X POST http://127.0.0.1:8080/users -H 'Content-Type: application/json' -d '{"login":"user6"}'
409 {"code":"login_taken","message":"Логин уже занят"}
```

- код ошибки: `login_taken`
- пользователей в базе: `6`
- приглашений в базе: `0`

В базе 6 пользователей, приглашений нет, заявок нет, друзей нет.

## 11. Список приглашённых

После регистрации U6 по коду U1 в списке приглашённых U1 есть U6, count равен 1. У U2 список пуст, count равен 0.


```
$ curl -s -X POST http://127.0.0.1:8080/users -H 'Content-Type: application/json' -d '{"login":"user6","referralCode":"DEMO0001"}'
200 {"id":6,"login":"user6","referralCode":"<8 символов>","inviterId":1}
```


```
$ curl -s -X GET http://127.0.0.1:8080/me/referrals -H 'X-User-Id: 1'
200 {"items":[{"id":6,"login":"user6"}],"count":1}
```

- приглашённые U1: `{"items":[{"id":6,"login":"user6"}],"count":1}`

```
$ curl -s -X GET http://127.0.0.1:8080/me/referrals -H 'X-User-Id: 2'
200 {"items":[],"count":0}
```

- приглашённые U2: `{"items":[],"count":0}`

В базе 6 пользователей, U1 пригласил U6, заявок нет, друзей нет.

## 12. Удаление друга

U6 и U1 становятся друзьями, U6 дважды удаляет U1 и оба раза получает 204. Списки друзей пусты, U6 остаётся приглашённым U1.


```
$ curl -s -X POST http://127.0.0.1:8080/users -H 'Content-Type: application/json' -d '{"login":"user6","referralCode":"DEMO0001"}'
200 {"id":6,"login":"user6","referralCode":"<8 символов>","inviterId":1}
```


```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests -H 'X-User-Id: 6' -H 'Content-Type: application/json' -d '{"recipientId":1}'
200 {"id":1,"status":"pending"}
```


```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests/1/accept -H 'X-User-Id: 1'
200 {"id":1,"status":"accepted"}
```


```
$ curl -s -X GET http://127.0.0.1:8080/friends -H 'X-User-Id: 6'
200 {"items":[{"id":1,"login":"user1"}]}
```

- друзья U6 до удаления: `{"items":[{"id":1,"login":"user1"}]}`

```
$ curl -s -X DELETE http://127.0.0.1:8080/friends/1 -H 'X-User-Id: 6'
204
```


```
$ curl -s -X DELETE http://127.0.0.1:8080/friends/1 -H 'X-User-Id: 6'
204
```


```
$ curl -s -X GET http://127.0.0.1:8080/friends -H 'X-User-Id: 6'
200 {"items":[]}
```

- друзья U6: `{"items":[]}`

```
$ curl -s -X GET http://127.0.0.1:8080/friends -H 'X-User-Id: 1'
200 {"items":[]}
```

- друзья U1: `{"items":[]}`

```
$ curl -s -X GET http://127.0.0.1:8080/me/referrals -H 'X-User-Id: 1'
200 {"items":[{"id":6,"login":"user6"}],"count":1}
```

- приглашённые U1: `{"items":[{"id":6,"login":"user6"}],"count":1}`
- кто пригласил U6 по базе: `1`

В базе 6 пользователей, U1 пригласил U6, заявки: №1 от U6 к U1 (accepted), друзей нет.

## 13. Повторные операции и сохранение данных

Повторная отправка открытой заявки возвращает тот же ID, повторное принятие не создаёт вторую дружбу. После перезапуска коды, заявки и связи на месте.


```
$ curl -s -X POST http://127.0.0.1:8080/users -H 'Content-Type: application/json' -d '{"login":"user6","referralCode":"DEMO0001"}'
200 {"id":6,"login":"user6","referralCode":"<8 символов>","inviterId":1}
```


```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests -H 'X-User-Id: 2' -H 'Content-Type: application/json' -d '{"recipientId":3}'
200 {"id":1,"status":"pending"}
```


```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests -H 'X-User-Id: 2' -H 'Content-Type: application/json' -d '{"recipientId":3}'
200 {"id":1,"status":"pending"}
```

- ID повторной заявки: `1`

```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests/1/accept -H 'X-User-Id: 3'
200 {"id":1,"status":"accepted"}
```


```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests/1/accept -H 'X-User-Id: 3'
200 {"id":1,"status":"accepted"}
```

- статус при повторном принятии: `accepted`
- пар U2 и U3 в таблице дружбы: `1`

```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests -H 'X-User-Id: 4' -H 'Content-Type: application/json' -d '{"recipientId":5}'
200 {"id":2,"status":"pending"}
```


В базе 6 пользователей, U1 пригласил U6, заявки: №1 от U2 к U3 (accepted), №2 от U4 к U5 (pending), дружат U2 и U3.

Здесь приложение перезапущено.


```
$ curl -s -X GET http://127.0.0.1:8080/me/referral-code -H 'X-User-Id: 1'
200 {"referralCode":"DEMO0001"}
```

- код U1: `DEMO0001`

```
$ curl -s -X GET http://127.0.0.1:8080/me/referral-code -H 'X-User-Id: 6'
200 {"referralCode":"<8 символов>"}
```

- код U6 тот же, что при регистрации: `да`

```
$ curl -s -X GET http://127.0.0.1:8080/me/referrals -H 'X-User-Id: 1'
200 {"items":[{"id":6,"login":"user6"}],"count":1}
```

- приглашённые U1: `{"items":[{"id":6,"login":"user6"}],"count":1}`

```
$ curl -s -X GET http://127.0.0.1:8080/friends -H 'X-User-Id: 2'
200 {"items":[{"id":3,"login":"user3"}]}
```

- друзья U2: `{"items":[{"id":3,"login":"user3"}]}`

```
$ curl -s -X GET http://127.0.0.1:8080/friend-requests/incoming -H 'X-User-Id: 5'
200 {"items":[{"id":2,"senderId":4,"status":"pending"}]}
```

- входящие U5: `{"items":[{"id":2,"senderId":4,"status":"pending"}]}`

В базе 6 пользователей, U1 пригласил U6, заявки: №1 от U2 к U3 (accepted), №2 от U4 к U5 (pending), дружат U2 и U3.

## 14. Просмотр исходящих заявок

У U2 две исходящие заявки по возрастанию ID. Первая открыта, вторая отклонена. У получателя U3 исходящих заявок нет.


```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests -H 'X-User-Id: 2' -H 'Content-Type: application/json' -d '{"recipientId":3}'
200 {"id":1,"status":"pending"}
```


```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests -H 'X-User-Id: 2' -H 'Content-Type: application/json' -d '{"recipientId":4}'
200 {"id":2,"status":"pending"}
```


```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests/2/reject -H 'X-User-Id: 4'
200 {"id":2,"status":"rejected"}
```


```
$ curl -s -X GET http://127.0.0.1:8080/friend-requests/outgoing -H 'X-User-Id: 2'
200 {"items":[{"id":1,"recipientId":3,"status":"pending"},{"id":2,"recipientId":4,"status":"rejected"}]}
```

- исходящие U2: `{"items":[{"id":1,"recipientId":3,"status":"pending"},{"id":2,"recipientId":4,"status":"rejected"}]}`

```
$ curl -s -X GET http://127.0.0.1:8080/friend-requests/outgoing -H 'X-User-Id: 3'
200 {"items":[]}
```

- исходящие U3: `{"items":[]}`

В базе 5 пользователей, приглашений нет, заявки: №1 от U2 к U3 (pending), №2 от U2 к U4 (rejected), друзей нет.

## 15. Отмена заявки

Заявку может отменить только отправитель. Повторная отмена безопасна. После отмены можно отправить новую заявку.


```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests -H 'X-User-Id: 2' -H 'Content-Type: application/json' -d '{"recipientId":3}'
200 {"id":1,"status":"pending"}
```


```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests/1/cancel -H 'X-User-Id: 3'
403 {"code":"not_request_sender","message":"Отменить заявку может только её отправитель"}
```

- код ошибки: `not_request_sender`

```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests/1/cancel -H 'X-User-Id: 2'
200 {"id":1,"status":"cancelled"}
```

- статус после отмены: `cancelled`

```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests/1/cancel -H 'X-User-Id: 2'
200 {"id":1,"status":"cancelled"}
```

- статус при повторной отмене: `cancelled`

```
$ curl -s -X GET http://127.0.0.1:8080/friend-requests/incoming -H 'X-User-Id: 3'
200 {"items":[]}
```

- входящие U3: `{"items":[]}`

```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests/1/accept -H 'X-User-Id: 3'
409 {"code":"decision_conflict","message":"Заявка отменена отправителем, решение по ней принять нельзя"}
```

- код ошибки: `decision_conflict`

```
$ curl -s -X POST http://127.0.0.1:8080/friend-requests -H 'X-User-Id: 2' -H 'Content-Type: application/json' -d '{"recipientId":3}'
200 {"id":2,"status":"pending"}
```

- статус новой заявки: `pending`
- история заявок U2 к U3: `cancelled, pending`
- дружеских пар: `0`

В базе 5 пользователей, приглашений нет, заявки: №1 от U2 к U3 (cancelled), №2 от U2 к U3 (pending), друзей нет.

## 16. Одновременные запросы

U2 и U3 одновременно отправляют друг другу заявки. Сервис принимает одну и возвращает 409 для встречной.


```bash
curl -s -X POST http://127.0.0.1:8080/friend-requests -H 'X-User-Id: 2' -H 'Content-Type: application/json' -d '{"recipientId":3}' &
curl -s -X POST http://127.0.0.1:8080/friend-requests -H 'X-User-Id: 3' -H 'Content-Type: application/json' -d '{"recipientId":2}' &
wait
```

Ответы приведены по статусу. Любое из двух направлений может получить 200. Числовой ID заменён на `<ID>`.

```
200 {"id":"<ID>","status":"pending"}
409 {"code":"counter_request_pending","message":"Этот пользователь уже отправил вам заявку: примите или отклоните её"}
```

- всего заявок: `1`
- открытых заявок с ID и направлением из ответа 200: `1`
- дружеских пар: `0`
