package ru.hackathon.friends.referrals;

import ru.hackathon.friends.http.ApiException;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Locale;

/** Привязка приглашения при регистрации. Методы транзакцией не управляют. */
public final class Referrals {
    private Referrals() {
    }

    /** strip() и верхний регистр; null остаётся null. */
    public static String normalize(String referralCode) {
        return referralCode == null ? null : referralCode.strip().toUpperCase(Locale.ROOT);
    }

    /**
     * Находит пригласившего по коду и записывает связь в referrals.
     *
     * @return ID пригласившего
     * @throws ru.hackathon.friends.http.ApiException 400 unknown_referral_code
     */
    public static long attach(Connection connection, long inviteeId, String referralCode) throws SQLException {
        long inviterId = ReferralRepository.findInviterId(connection, normalize(referralCode), inviteeId)
                .orElseThrow(() -> new ApiException(400, "unknown_referral_code", "Код приглашения не найден"));
        ReferralRepository.insert(connection, inviteeId, inviterId);
        return inviterId;
    }
}
