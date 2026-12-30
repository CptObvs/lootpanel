-- Epic accounts whose free games LootPanel claims itself, without a bot.
CREATE TABLE epic_accounts (
    user_id         varchar(36) PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    epic_id         varchar(64)  NOT NULL UNIQUE,
    display_name    varchar(100) NOT NULL,
    country         varchar(2)   NOT NULL,
    -- Encrypted. Null once Epic has ended the login.
    session         varchar,
    renew_at        timestamp with time zone NOT NULL,
    last_checked_at timestamp with time zone
);

CREATE TABLE epic_claims (
    user_id     varchar(36)  NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    offer_id    varchar(64)  NOT NULL,
    title       varchar(200) NOT NULL,
    state       varchar      NOT NULL,
    detail      varchar      NOT NULL,
    -- Epic has refused or not confirmed it, so LootPanel only looks whether the user has claimed it.
    only_look   boolean      NOT NULL,
    tried_at    timestamp with time zone NOT NULL,
    next_try_at timestamp with time zone NOT NULL,
    PRIMARY KEY (user_id, offer_id)
);
