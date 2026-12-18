package ru.hackathon.friends.referrals;

/** Приглашённый пользователь в ответе GET /me/referrals. */
public record Invitee(long id, String login) {
}
