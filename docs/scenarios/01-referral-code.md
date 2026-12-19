# Сценарий 1. Получение реферального кода

## Что проверяет

U1 запрашивает свой реферальный код и получает `DEMO0001`. Повторный запрос возвращает тот же код и снова `200`.

## Зачем

По ТЗ 2.2 код выдаётся при регистрации и после этого не меняется, а его срок действия не ограничен. Если бы сервис генерировал код при каждом запросе, ссылка, которую пользователь уже разослал друзьям, перестала бы работать, и приглашения по ней не засчитывались бы.

## Как работает

Маршрут `GET /me/referral-code` защищённый: `Router` проверяет заголовок `X-User-Id` и наличие такого пользователя в базе, иначе отвечает `401 invalid_user_id`.

Обработчик `UsersModule.referralCode` в одной транзакции вызывает `UserRepository.findReferralCode`, а тот выполняет `SELECT referral_code FROM users WHERE id = ?`. Код только читается, нового кода этот маршрут не создаёт.

Код появляется один раз, при вставке пользователя в `UserRepository.insert`. Его генерирует `ReferralCodes.generate`: 8 символов из `A–Z` и `0–9`, источник случайности `SecureRandom`. База держит правила кода сама:

- `users_unique_referral_code` не даёт двум пользователям одинаковый код;
- `users_referral_code_format` проверяет шаблон `^[A-Z0-9]{8}$`.

При совпадении с уже выданным кодом вставка идёт с `ON CONFLICT ON CONSTRAINT users_unique_referral_code DO NOTHING`, и `insert` пробует новый код, всего до 5 попыток.

Демо-пользователи U1–U5 получают коды с `DEMO0001` по `DEMO0005` из `scripts/seed.sql`.

## Запросы и ответы

```
$ curl -s http://127.0.0.1:8080/me/referral-code -H 'X-User-Id: 1'
200 {"referralCode":"DEMO0001"}
$ curl -s http://127.0.0.1:8080/me/referral-code -H 'X-User-Id: 1'
200 {"referralCode":"DEMO0001"}
```

Полный прогон с состоянием базы: [docs/scenarios.md, сценарий 1](../scenarios.md#1-получение-реферального-кода).

## Чем доказано

- [`AcceptanceTest.s01_referralCodeIsStable`](../../src/test/java/ru/hackathon/friends/acceptance/AcceptanceTest.java#L75) проверяет сценарий целиком через HTTP.
- `UsersApiTest.referralCodeIsStable`: два запроса подряд возвращают один и тот же код.
- `UsersApiTest.referralCodeRequiresUser`: без `X-User-Id` ответ `401`.
- `ReferralCodesTest.codesHaveEightAllowedCharacters` и `codesAreRandom`: формат и случайность кода.
- `PersistenceTest.dataSurvivesRestart`: код пользователя тот же после перезапуска приложения.
- `scripts/scenarios.sh`, сценарий 1.

## Частые вопросы

**Что будет, если сгенерированный код уже занят?** Вставка не проходит из-за уникального ограничения, и `UserRepository.insert` пробует другой код. На пятой неудаче регистрация завершается ошибкой `500`. Кодов 36⁸, почти 3 триллиона, так что даже одно совпадение маловероятно, а пять подряд не случаются.

**Можно ли сменить код?** Нет. Маршрута для смены нет, и ни один запрос сервиса не обновляет `users.referral_code`.
