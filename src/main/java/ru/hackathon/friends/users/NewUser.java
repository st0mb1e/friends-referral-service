package ru.hackathon.friends.users;

/** Строка users сразу после вставки. */
public record NewUser(long id, String login, String referralCode) {
}
