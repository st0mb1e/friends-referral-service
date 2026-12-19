# Сценарий 2. Регистрация по действительному коду

## Что проверяет

Новый пользователь user6 регистрируется по коду `DEMO0001`. Появляются U6 и запись о том, что его пригласил U1. У U1 один приглашённый, списки друзей у обоих пустые.

## Зачем

Это основная операция реферальной системы (ТЗ 2.3). Пользователь и запись о пригласившем должны появиться вместе, в одной транзакции: иначе возможен пользователь, который пришёл по приглашению, а приглашение не засчитано. Пустые списки друзей проверяют ещё одно правило из рекомендаций ТЗ: приглашение не делает людей друзьями, для дружбы нужна заявка и согласие.

## Как работает

Маршрут `POST /users` публичный, заголовок `X-User-Id` для него не нужен. Код принимается двумя способами, как требует ТЗ 2.3: полем `referralCode` в теле или параметром ссылки `?ref=`. `UsersModule.chooseReferralCode` приводит оба к одному виду через `Referrals.normalize` (обрезка пробелов и верхний регистр). Если переданы оба и они различаются, ответ `400 conflicting_referral_code`.

Дальше всё выполняется в одной транзакции `transactions.run`:

1. `UserRepository.insert` вставляет строку в `users` с новым кодом. Занятый логин даёт `409 login_taken` ещё до проверки кода, в порядке ТЗ 2.3.
2. `Referrals.attach` ищет пригласившего: `SELECT id FROM users WHERE referral_code = ?`. Не нашёл, значит `400 unknown_referral_code` (сценарий 3).
3. `ReferralRepository.insert` пишет строку `(invitee_id, inviter_id)` в `referrals`.

Схема `referrals` держит правила сама. Первичный ключ `invitee_id` оставляет у пользователя только одного пригласившего, а `referrals_different_users` запрещает пригласить самого себя. Таблицу `friendships` регистрация не трогает, поэтому друзей после неё нет.

В ответе ID нового пользователя, его собственный код и `inviterId`.

## Запросы и ответы

```
$ curl -s -X POST http://127.0.0.1:8080/users -H 'Content-Type: application/json' \
    -d '{"login":"user6","referralCode":"DEMO0001"}'
200 {"id":6,"login":"user6","referralCode":"<8 символов>","inviterId":1}
$ curl -s http://127.0.0.1:8080/me/referrals -H 'X-User-Id: 1'
200 {"items":[{"id":6,"login":"user6"}],"count":1}
$ curl -s http://127.0.0.1:8080/friends -H 'X-User-Id: 6'
200 {"items":[]}
```

Тот же результат даёт `POST /users?ref=DEMO0001` с телом `{"login":"user6"}`. Полный прогон: [docs/scenarios.md, сценарий 2](../scenarios.md#2-регистрация-по-действительному-коду).

## Чем доказано

- [`AcceptanceTest.s02_registrationWithValidCode`](../../src/test/java/ru/hackathon/friends/acceptance/AcceptanceTest.java#L85) проверяет сценарий целиком через HTTP.
- `UsersApiTest.registersByCodeInBody` и `registersByLinkCode`: оба способа передать код дают одинаковый результат.
- `UsersApiTest.conflictingCodesAreRejected`, `UsersModuleTest.codeFromBodyOrLinkIsNormalized`: разные коды в теле и ссылке, нормализация.
- `ReferralsApiTest.registrationByCodeCreatesLink`: строка в `referrals` после регистрации.
- `ReferralsTest.attachRecordsInviter` и `secondInvitationOfSameUserFails`: запись связи и запрет второго пригласившего.
- `scripts/scenarios.sh`, сценарий 2.

## Частые вопросы

**Почему код нечувствителен к регистру?** Пользователь может набрать код вручную. `Referrals.normalize` приводит его к верхнему регистру, а в базе коды хранятся только в верхнем.

**Можно ли добавить пригласившего после регистрации?** Нет (ТЗ 2.4). Отдельного маршрута нет, а повторная вставка для того же `invitee_id` нарушит первичный ключ.
