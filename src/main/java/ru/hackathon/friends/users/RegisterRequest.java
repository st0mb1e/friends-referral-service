package ru.hackathon.friends.users;

/** Тело POST /users. referralCode можно не передавать. */
public record RegisterRequest(String login, String referralCode) {
}
