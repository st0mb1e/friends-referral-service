package ru.hackathon.friends.users;

/** Ответ регистрации. inviterId равен null, если пользователь пришёл без приглашения. */
public record RegisterResponse(long id, String login, String referralCode, Long inviterId) {
}
