CREATE TABLE users (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    login text NOT NULL,
    referral_code varchar(8) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT users_unique_login UNIQUE (login),
    CONSTRAINT users_unique_referral_code UNIQUE (referral_code),
    CONSTRAINT users_nonblank_login CHECK (btrim(login) <> ''),
    CONSTRAINT users_referral_code_format CHECK (referral_code ~ '^[A-Z0-9]{8}$')
);
