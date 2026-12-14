package ru.hackathon.friends.referrals;

import java.util.List;

/** Ответ GET /me/referrals: count всегда равен items.size(). */
public record InviteesResponse(List<Invitee> items, int count) {
    public static InviteesResponse of(List<Invitee> items) {
        return new InviteesResponse(List.copyOf(items), items.size());
    }
}
