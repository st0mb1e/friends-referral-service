package ru.hackathon.friends.referrals;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.OptionalLong;

/** Единственный класс, который пишет в таблицу referrals. */
public final class ReferralRepository {
    private ReferralRepository() {
    }

    /** ID пользователя с таким кодом (код уже нормализован). */
    public static OptionalLong findInviterId(Connection connection, String referralCode) throws SQLException {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }

    public static void insert(Connection connection, long inviteeId, long inviterId) throws SQLException {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }

    /** Приглашённые по возрастанию id. */
    public static List<Invitee> listInvitees(Connection connection, long inviterId) throws SQLException {
        throw new UnsupportedOperationException("Ещё не реализовано");
    }
}
