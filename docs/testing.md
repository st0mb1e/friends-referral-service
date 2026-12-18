# Результаты проверок

Регистрация с приглашением и без него, выдача кода, просмотр приглашённых, отправка и обработка заявок, просмотр и удаление друзей проверены через HTTP и PostgreSQL. Выполнены все 13 обязательных сценариев и три дополнительных задания. [Протокол](scenarios.md) содержит запросы, фактические ответы и состояние базы.

## Контрольный прогон

18 декабря 2026 года проверен [коммит `de7f81a`](https://github.com/st0mb1e/friends-referral-service/commit/de7f81a53b061198d08ec990b62c86b50bfc023f) с тестами и сценариями. Версия приложения соответствует [`0f270b8`](https://github.com/st0mb1e/friends-referral-service/commit/0f270b806e4b04be707a505268e17313a66aab5f). Проверки выполнены локально на JDK 21.0.3 с целевой версией Java 17, Maven 3.9.8, Docker Compose 2.29.7 и PostgreSQL 17.12. Для изоляции использовались отдельный контейнер и свободные локальные порты.

| Запуск | Найдено | Выполнено | Неудачных проверок | Ошибок | Пропущено |
| --- | ---: | ---: | ---: | ---: | ---: |
| `mvn -B test` без `TEST_DB_URL` | 123 | 30 | 0 | 0 | 93 |
| `mvn -B verify` с PostgreSQL | 123 | 123 | 0 | 0 | 0 |
| В том числе `AcceptanceTest` с PostgreSQL | 13 | 13 | 0 | 0 | 0 |

Итог Maven с базой и отдельного прогона `scripts/scenarios.sh` с остановкой и повторным запуском процесса Java приведён ниже. Проверки HTTP не прибавляются к числу тестов JUnit.

```text
[INFO] Tests run: 123, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS

OK 13/13
доп. 3/3
```

При повторном прогоне с перезапуском протокол совпал после подстановки стандартного адреса сервиса. Случайные персональные коды и ID заявки в параллельном сценарии заменены в протоколе на метки. Скрипт сверяет исходные значения до замены.

## Как повторить

### С PostgreSQL

Из корня репозитория при стандартных настройках достаточно двух команд.

```bash
docker compose up -d --wait db
scripts/verify.sh
```

[Скрипт](../scripts/verify.sh) вызывает Maven, затем проверяет в `target/surefire-reports/TEST-*.xml` отсутствие пропусков и наличие результатов всех 13 методов `AcceptanceTest`. При любом пропуске скрипт возвращает ненулевой код. При других настройках адрес и учётные данные можно передать вручную. Для запуска Maven напрямую используется та же конфигурация.

```bash
TEST_DB_URL=jdbc:postgresql://127.0.0.1:55432/friends \
TEST_DB_USER=friends TEST_DB_PASSWORD=friends mvn -B verify
```

Тесты с БД используют временные схемы PostgreSQL. Пользователю БД нужны права на их создание и удаление. [TestDatabase](../src/test/java/ru/hackathon/friends/support/TestDatabase.java) применяет миграции в новой схеме, [TestApp](../src/test/java/ru/hackathon/friends/support/TestApp.java) запускает HTTP-сервер на свободном порту. Отдельный экземпляр приложения для JUnit не нужен.

### Без PostgreSQL

```bash
unset TEST_DB_URL TEST_DB_USER TEST_DB_PASSWORD
mvn -B test
```

Так проверяются правила переходов статусов, разбор запросов и другая логика без PostgreSQL. Аннотация [DatabaseTest](../src/test/java/ru/hackathon/friends/support/DatabaseTest.java) отключает тесты с базой, если `TEST_DB_URL` пуст или отсутствует. В таком режиме `BUILD SUCCESS` подтверждает только часть проверок.

### На запущенном приложении

В первом терминале после сборки запускается `java -jar target/friends-referral-service.jar`. Во втором выполняется одна из команд ниже. [Инструкция по запуску](../README.md#локальный-запуск) описывает перезапуск и подготовку U1–U5.

> Перед каждым сценарием скрипт очищает четыре таблицы и сбрасывает ID через [reset.sh](../scripts/reset.sh). Для демонстрации нужна отдельная база без ценных данных.

| Команда | Что выполняется |
| --- | --- |
| `scripts/scenarios.sh` | Полный прогон. Перед подтверждением шага 13 нужно перезапустить Java с прежней базой |
| `scripts/scenarios.sh --markdown` | Полный прогон с записью [протокола](scenarios.md) |
| `scripts/scenarios.sh --no-restart` | Все проверки без остановки процесса. В шаге 13 выполняется повторное чтение |
| `scripts/scenarios.sh --no-restart --no-extra` | Только обязательные проверки без остановки процесса |

## Обязательные сценарии

Имена методов взяты из XML-отчётов Surefire полного прогона. Название каждого сценария ведёт к его карточке, имя теста ведёт к исходному коду метода.

| № | Сценарий | Приёмочный тест | Тест модуля | Проверенный результат |
| --- | --- | --- | --- | --- |
| 1 | [Получение реферального кода](scenarios/01-referral-code.md) | [`AcceptanceTest.s01_referralCodeIsStable`](../src/test/java/ru/hackathon/friends/acceptance/AcceptanceTest.java#L73) | [`UsersApiTest.referralCodeIsStable`](../src/test/java/ru/hackathon/friends/users/UsersApiTest.java#L81) | Два ответа `200` с кодом `DEMO0001` |
| 2 | [Регистрация по действительному коду](scenarios/02-registration-with-code.md) | [`AcceptanceTest.s02_registrationWithValidCode`](../src/test/java/ru/hackathon/friends/acceptance/AcceptanceTest.java#L82) | [`ReferralsApiTest.registrationByCodeCreatesLink`](../src/test/java/ru/hackathon/friends/referrals/ReferralsApiTest.java#L80) | U1 пригласил U6. У обоих пустой список друзей |
| 3 | [Регистрация с неизвестным кодом](scenarios/03-unknown-code.md) | [`AcceptanceTest.s03_unknownCodeCreatesNothing`](../src/test/java/ru/hackathon/friends/acceptance/AcceptanceTest.java#L106) | [`UsersApiTest.unknownCodeCreatesNothing`](../src/test/java/ru/hackathon/friends/users/UsersApiTest.java#L165) | `400 unknown_referral_code`, пять пользователей, приглашений нет |
| 4 | [Отправка заявки](scenarios/04-send-request.md) | [`AcceptanceTest.s04_sendRequest`](../src/test/java/ru/hackathon/friends/acceptance/AcceptanceTest.java#L114) | [`FriendRequestsApiTest.sendCreatesPendingRequest`](../src/test/java/ru/hackathon/friends/requests/FriendRequestsApiTest.java#L49) | Одна заявка `pending`, друзей нет |
| 5 | [Получение входящих заявок](scenarios/05-incoming-requests.md) | [`AcceptanceTest.s05_incomingRequests`](../src/test/java/ru/hackathon/friends/acceptance/AcceptanceTest.java#L132) | [`FriendRequestsApiTest.incomingShowsOnlyRecipientsPending`](../src/test/java/ru/hackathon/friends/requests/FriendRequestsApiTest.java#L125) | Только U3 видит открытую заявку от U2 |
| 6 | [Принятие заявки](scenarios/06-accept-request.md) | [`AcceptanceTest.s06_acceptRequest`](../src/test/java/ru/hackathon/friends/acceptance/AcceptanceTest.java#L160) | [`DecisionsApiTest.acceptCreatesFriendship`](../src/test/java/ru/hackathon/friends/decisions/DecisionsApiTest.java#L39) | `accepted`, одна пара в БД, оба видят друг друга |
| 7 | [Отклонение заявки](scenarios/07-reject-request.md) | [`AcceptanceTest.s07_rejectRequest`](../src/test/java/ru/hackathon/friends/acceptance/AcceptanceTest.java#L177) | [`FriendRequestsApiTest.newRequestAfterRejectIsAllowed`](../src/test/java/ru/hackathon/friends/requests/FriendRequestsApiTest.java#L82) | `rejected`, следующая заявка получает другой ID |
| 8 | [Запрещённое действие и встречная заявка](scenarios/08-forbidden-and-counter.md) | [`AcceptanceTest.s08_forbiddenAndCounter`](../src/test/java/ru/hackathon/friends/acceptance/AcceptanceTest.java#L195) | [`DecisionsApiTest.strangerGets403`](../src/test/java/ru/hackathon/friends/decisions/DecisionsApiTest.java#L60)<br>[`FriendRequestsApiTest.counterRequestIsRejected`](../src/test/java/ru/hackathon/friends/requests/FriendRequestsApiTest.java#L73) | У постороннего `403`, у встречной заявки `409`. Исходная остаётся открытой |
| 9 | [Получение списка друзей](scenarios/09-friend-list.md) | [`AcceptanceTest.s09_friendLists`](../src/test/java/ru/hackathon/friends/acceptance/AcceptanceTest.java#L208) | [`FriendshipsApiTest.friendsListedOnBothSides`](../src/test/java/ru/hackathon/friends/friendships/FriendshipsApiTest.java#L33) | Списки симметричны и не меняются при повторном чтении |
| 10 | [Регистрация без кода](scenarios/10-registration-without-code.md) | [`AcceptanceTest.s10_registrationWithoutCode`](../src/test/java/ru/hackathon/friends/acceptance/AcceptanceTest.java#L232) | [`UsersApiTest.registersWithoutInvitation`](../src/test/java/ru/hackathon/friends/users/UsersApiTest.java#L33) | Код выдан, `inviterId` равен `null`. Дубликат логина даёт `409` |
| 11 | [Список приглашённых](scenarios/11-invitees.md) | [`AcceptanceTest.s11_invitees`](../src/test/java/ru/hackathon/friends/acceptance/AcceptanceTest.java#L255) | [`ReferralsApiTest.listsInviteesWithCount`](../src/test/java/ru/hackathon/friends/referrals/ReferralsApiTest.java#L38) | У U1 в списке U6 и `count=1`. У U2 `count=0` |
| 12 | [Удаление друга](scenarios/12-unfriend.md) | [`AcceptanceTest.s12_unfriend`](../src/test/java/ru/hackathon/friends/acceptance/AcceptanceTest.java#L284) | [`FriendshipsApiTest.unfriendKeepsInvitationAndRequests`](../src/test/java/ru/hackathon/friends/friendships/FriendshipsApiTest.java#L106) | Два ответа `204`, дружбы нет, приглашение сохранено |
| 13 | [Повторные операции и сохранение данных](scenarios/13-repeats-and-restart.md) | [`AcceptanceTest.s13_repeatsAndRestart`](../src/test/java/ru/hackathon/friends/acceptance/AcceptanceTest.java#L312) | [`PostgresTest.secondStartupKeepsTheUserAndEnablesProtectedRequests`](../src/test/java/ru/hackathon/friends/db/PostgresTest.java#L92) | При повторах один ID и одна дружба. После перезапуска сохранились коды, приглашение, дружба и открытая заявка |

## Дополнительные задания

| № | Сценарий | Тесты | Проверенный результат |
| --- | --- | --- | --- |
| 14 | [Просмотр исходящих заявок](scenarios/14-outgoing-requests.md) | [`OutgoingRequestsApiTest.listsAllStatusesInOrder`](../src/test/java/ru/hackathon/friends/requests/OutgoingRequestsApiTest.java#L17)<br>[`OutgoingRequestsApiTest.showsOnlyOwnRequests`](../src/test/java/ru/hackathon/friends/requests/OutgoingRequestsApiTest.java#L38) | У U2 в исходящих заявки к U3 и U4 со статусами `pending` и `rejected`. У U3 список пуст |
| 15 | [Отмена заявки](scenarios/15-cancel-request.md) | [`CancelApiTest.cancelTwiceIsOk`](../src/test/java/ru/hackathon/friends/decisions/CancelApiTest.java#L51)<br>[`CancelApiTest.newRequestAfterCancel`](../src/test/java/ru/hackathon/friends/decisions/CancelApiTest.java#L97) | Чужая отмена даёт `403`. Повторная отмена отправителем даёт `200`. В истории `cancelled` и новая `pending` |
| 16 | [Одновременные запросы](scenarios/16-concurrent-requests.md) | [`FriendRequestsConcurrencyTest.simultaneousCounterRequestsLeaveOnePending`](../src/test/java/ru/hackathon/friends/requests/FriendRequestsConcurrencyTest.java#L26) | В каждом из 20 раундов получены `200` и `409 counter_request_pending`. Открыта одна заявка |

## Ошибки, откат и параллельность

- [`RouterTest.checksIdentityAndParsesPathParameters`](../src/test/java/ru/hackathon/friends/http/RouterTest.java#L63) проверяет отказ без корректной идентификации. [`UsersApiTest.malformedBodyIsRejected`](../src/test/java/ru/hackathon/friends/users/UsersApiTest.java#L74) проверяет `400 invalid_json` без создания пользователя.
- [`UsersApiTest.registersByLinkCode`](../src/test/java/ru/hackathon/friends/users/UsersApiTest.java#L156) проверяет `?ref=`. [`UsersApiTest.conflictingCodesAreRejected`](../src/test/java/ru/hackathon/friends/users/UsersApiTest.java#L100) проверяет расхождение кодов в теле и ссылке. [`UsersApiTest.ownCodeDoesNotAllowRegisteringAgain`](../src/test/java/ru/hackathon/friends/users/UsersApiTest.java#L147) подтверждает `409 login_taken` при повторной регистрации со своим кодом.
- [`UsersApiTest.retriesTakenCodeWithoutDuplicatingInvitation`](../src/test/java/ru/hackathon/friends/users/UsersApiTest.java#L118) принудительно подставляет занятый код при первой вставке в тестовой схеме. После повторной попытки в базе один новый пользователь, его код совпадает с ответом, а связь с U1 записана ровно один раз.
- [`ReferralsTest.failedAttachRollsBackTheUser`](../src/test/java/ru/hackathon/friends/referrals/ReferralsTest.java#L56) проверяет откат регистрации при ошибке записи приглашения. [`DecisionsApiTest.acceptAfterUnfriendDoesNotRestore`](../src/test/java/ru/hackathon/friends/decisions/DecisionsApiTest.java#L80) подтверждает, что повторное принятие старой заявки не восстанавливает удалённую дружбу.
- [`FriendRequestsConcurrencyTest.simultaneousRepeatsReturnSameId`](../src/test/java/ru/hackathon/friends/requests/FriendRequestsConcurrencyTest.java#L48) проверяет совпадение ID при десяти одновременных отправках. [`DecisionsConcurrencyTest.parallelAcceptsCreateOneFriendship`](../src/test/java/ru/hackathon/friends/decisions/DecisionsConcurrencyTest.java#L51) проверяет единственность дружбы. [`DecisionsConcurrencyTest.parallelAcceptAndRejectEndInOneDecision`](../src/test/java/ru/hackathon/friends/decisions/DecisionsConcurrencyTest.java#L68) проверяет, что при разных решениях сохраняется одно.
- [`SendDuringAcceptTest.repeatCannotOpenAnotherRequestForFriends`](../src/test/java/ru/hackathon/friends/requests/SendDuringAcceptTest.java#L21) воспроизводит принятие прежней заявки между проверкой дружбы и поиском открытой заявки. Повторная отправка получает `409 already_friends`. В базе одна дружба, одна принятая заявка и ни одной открытой.

## Ограничения

- `X-User-Id` определяет текущего пользователя. Сервис доверяет заголовку и не проверяет личность по паролю или токену.
- Списки выдаются целиком, без пагинации. Время ответа при больших объёмах данных не измерялось.
- Параллельные запросы проверены на одной машине с одним экземпляром сервиса и PostgreSQL. Нагрузочные испытания и отказоустойчивость нескольких экземпляров не проверялись.
- В сценарии 13 перезапускается Java с прежней базой. Восстановление PostgreSQL после сбоя в этот сценарий не входит.
