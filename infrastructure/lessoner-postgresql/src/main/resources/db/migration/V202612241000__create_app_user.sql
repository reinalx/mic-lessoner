CREATE TABLE app_user (
    owner_id      uuid         PRIMARY KEY,
    username      varchar(100) NOT NULL UNIQUE,
    password_hash varchar(60)  NOT NULL,
    active        boolean      NOT NULL,
    created_at    timestamptz  NOT NULL,
    updated_at    timestamptz  NOT NULL
);

DROP TABLE password_fingerprint;
