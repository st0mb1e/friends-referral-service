CREATE TABLE referrals (
    invitee_id bigint PRIMARY KEY REFERENCES users (id),
    inviter_id bigint NOT NULL REFERENCES users (id),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT referrals_different_users CHECK (inviter_id <> invitee_id)
);

CREATE INDEX referrals_by_inviter ON referrals (inviter_id, invitee_id);
