# Сценарий 10. Регистрация без кода

## Что проверяет

Новый пользователь регистрируется без кода и получает ID и собственный код, пригласившего у него нет. Повторная регистрация с тем же логином возвращает `409`.

## Зачем

Приглашение необязательно: прийти в сервис можно и самому (ТЗ 2.1). Такой пользователь сразу получает свой код и может звать других. Уникальность логина защищает от двух учётных записей с одним именем, и второй пользователь при ошибке не создаётся.

## Как работает

Маршрут `POST /users` публичный. `UsersModule.validLogin` убирает пробелы по краям и проверяет логин: пустой, из одних пробелов или длиннее 64 символов даёт `400 invalid_login`. Код не передан ни в теле, ни в `?ref=`, поэтому `chooseReferralCode` возвращает `null` и `Referrals.attach` не вызывается.

`UserRepository.insert` вставляет строку в `users` и генерирует код (сценарий 1). В ответе `inviterId` равен `null`, строки в `referrals` нет.

Уникальность логина держит база: ограничение `users_unique_login`. При повторной регистрации PostgreSQL отвечает ошибкой уникальности, `Sql.isUniqueViolation` узнаёт её по имени ограничения, и `UserRepository.insert` превращает её в `409 login_taken`. Транзакция откатывается, второй строки нет. Проверка через базу, а не предварительным `SELECT`, работает и тогда, когда два запроса с одним логином приходят одновременно.

Логин сохраняется как прислан, без обрезки и смены регистра. `user6` и `User6` считаются разными логинами.

## Запросы и ответы

```
$ curl -s -X POST http://127.0.0.1:8080/users -H 'Content-Type: application/json' -d '{"login":"user6"}'
200 {"id":6,"login":"user6","referralCode":"<8 символов>","inviterId":null}
$ curl -s -X POST http://127.0.0.1:8080/users -H 'Content-Type: application/json' -d '{"login":"user6"}'
409 {"code":"login_taken","message":"Логин уже занят"}
```

В базе 6 пользователей, в `referrals` пусто. Полный прогон: [docs/scenarios.md, сценарий 10](../scenarios.md#10-регистрация-без-кода).

## Чем доказано

- [`AcceptanceTest.s10_registrationWithoutCode`](../../src/test/java/ru/hackathon/friends/acceptance/AcceptanceTest.java#L248) проверяет сценарий целиком через HTTP.
- `UsersApiTest.registersWithoutInvitation`: ID, код и `inviterId: null`, строки в `referrals` нет.
- `UsersApiTest.duplicateLoginIsRejected`: `409`, пользователей по-прежнему 6.
- `UsersApiTest.invalidLoginIsRejected`, `malformedBodyIsRejected`, `UsersModuleTest.blankOrLongLoginIsRejected`: некорректный логин и тело запроса.
- `UsersModuleTest.loginIsStrippedOnly`: пробелы по краям убираются, регистр не меняется.
- `SqlTest.recognisesTheViolatedConstraintByName`: распознавание нарушенного ограничения.
- `scripts/scenarios.sh`, сценарий 10.

## Частые вопросы

**Почему 409, а не 400?** Сам запрос корректный, он конфликтует с данными, которые уже есть в базе. ТЗ 2.1 и 4.5 требуют `409`.

**Что если кто-то повторно регистрирует существующего пользователя с его же кодом?** Логин уже занят, поэтому `409` (ТЗ 2.3). Логин проверяется раньше кода.
