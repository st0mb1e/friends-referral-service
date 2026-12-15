ALTER TABLE friend_requests
    DROP CONSTRAINT friend_requests_valid_status,
    ADD CONSTRAINT friend_requests_valid_status
        CHECK (status IN ('pending', 'accepted', 'rejected', 'cancelled'));
