package ru.hackathon.friends.referrals;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;

/** Единственный класс, который пишет в таблицу referrals. */
public final class ReferralRepository {
    private ReferralRepository() {
    }

    /**
     * ID пользователя с таким кодом, кроме самого регистрирующегося. Его строка уже вставлена,
     * и случайный код может совпасть с введённым.
     */
    public static OptionalLong findInviterId(Connection connection, String referralCode, long inviteeId)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id FROM users WHERE referral_code = ? AND id <> ?")) {
            statement.setString(1, referralCode);
            statement.setLong(2, inviteeId);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next() ? OptionalLong.of(rows.getLong(1)) : OptionalLong.empty();
            }
        }
    }

    /** Записывает, кто пригласил пользователя. У пользователя один пригласивший: повторная запись нарушит первичный ключ. */
    public static void insert(Connection connection, long inviteeId, long inviterId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO referrals (invitee_id, inviter_id) VALUES (?, ?)")) {
            statement.setLong(1, inviteeId);
            statement.setLong(2, inviterId);
            statement.executeUpdate();
        }
    }

    /** Приглашённые по возрастанию id. */
    public static List<Invitee> listInvitees(Connection connection, long inviterId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT u.id, u.login FROM referrals r JOIN users u ON u.id = r.invitee_id "
                        + "WHERE r.inviter_id = ? ORDER BY u.id")) {
            statement.setLong(1, inviterId);
            try (ResultSet rows = statement.executeQuery()) {
                List<Invitee> invitees = new ArrayList<>();
                while (rows.next()) {
                    invitees.add(new Invitee(rows.getLong(1), rows.getString(2)));
                }
                return invitees;
            }
        }
    }
}
