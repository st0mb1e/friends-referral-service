BEGIN;
TRUNCATE friendships, friend_requests, referrals, users RESTART IDENTITY;
INSERT INTO users (login, referral_code)
SELECT 'user' || g, 'DEMO000' || g FROM generate_series(1, 5) AS g;
COMMIT;
