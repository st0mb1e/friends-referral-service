CREATE TABLE friend_requests (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    sender_id bigint NOT NULL REFERENCES users (id),
    recipient_id bigint NOT NULL REFERENCES users (id),
    status text NOT NULL DEFAULT 'pending',
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT friend_requests_different_users CHECK (sender_id <> recipient_id),
    CONSTRAINT friend_requests_valid_status CHECK (status IN ('pending', 'accepted', 'rejected'))
);

CREATE UNIQUE INDEX friend_requests_one_pending_per_pair
    ON friend_requests (LEAST(sender_id, recipient_id), GREATEST(sender_id, recipient_id))
    WHERE status = 'pending';

CREATE INDEX friend_requests_incoming_pending ON friend_requests (recipient_id, id)
    WHERE status = 'pending';
