# Сценарий 11. Список приглашённых

## Что проверяет

После регистрации U6 по коду U1 в списке приглашённых U1 есть U6, количество 1. У U2 список пуст, количество 0.

## Зачем

Пользователь должен видеть результат своих приглашений: кого он привёл и сколько их (ТЗ 2.4). Просматривать можно только собственный список. Пустой список у U2 проверяет, что чужие приглашения к нему не попадают.

## Как работает

Маршрут `GET /me/referrals` защищённый. Пригласивший берётся из `X-User-Id`, поэтому параметра с ID владельца списка нет и чужой список запросить нельзя.

`ReferralRepository.listInvitees` выполняет:

```sql
SELECT u.id, u.login FROM referrals r JOIN users u ON u.id = r.invitee_id
WHERE r.inviter_id = ? ORDER BY u.id
```

Запрос обслуживает индекс `referrals_by_inviter` по `(inviter_id, invitee_id)`. `InviteesResponse.of` собирает ответ: `items` с ID и логинами и `count`, который всегда равен длине `items`.

Связь в `referrals` пишется только при регистрации по коду (сценарий 2) и больше не меняется. На неё не влияют ни заявки, ни дружба, ни её удаление (сценарий 12).

## Запросы и ответы

```
$ curl -s http://127.0.0.1:8080/me/referrals -H 'X-User-Id: 1'
200 {"items":[{"id":6,"login":"user6"}],"count":1}
$ curl -s http://127.0.0.1:8080/me/referrals -H 'X-User-Id: 2'
200 {"items":[],"count":0}
```

Полный прогон с регистрацией U6: [docs/scenarios.md, сценарий 11](../scenarios.md#11-список-приглашённых).

## Чем доказано

- [`AcceptanceTest.s11_invitees`](../../src/test/java/ru/hackathon/friends/acceptance/AcceptanceTest.java#L255) проверяет сценарий целиком через HTTP.
- `ReferralsApiTest.listsInviteesWithCount`: список и количество.
- `ReferralsApiTest.emptyListForUserWithoutInvitees`: пустой список и `count: 0`.
- `ReferralsApiTest.listShowsOnlyOwnInvitees`: только свои приглашённые.
- `ReferralsApiTest.requiresUser`: без `X-User-Id` ответ `401`.
- `scripts/scenarios.sh`, сценарий 11.

## Частые вопросы

**Зачем `count`, если можно посчитать длину списка?** ТЗ 2.4 называет общее количество отдельным полем ответа. Оно считается из того же списка, поэтому разойтись с ним не может.

**Что будет с приглашением, если U6 и U1 подружатся, а потом удалят друг друга?** Ничего: приглашение лежит в `referrals`, удаление дружбы стирает строку только в `friendships`. Это сценарий 12.
