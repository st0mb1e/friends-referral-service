CREATE TABLE friendships (
    user_low_id bigint REFERENCES users (id),
    user_high_id bigint REFERENCES users (id),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_low_id, user_high_id),
    CONSTRAINT friendships_ordered_pair CHECK (user_low_id < user_high_id)
);

CREATE INDEX friendships_by_high_user ON friendships (user_high_id, user_low_id);
