-- LootPanel claims games itself not only at Epic, so the accounts and claims of all stores share their tables.
CREATE TABLE store_accounts (
    user_id          varchar(36)  NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    store            varchar(20)  NOT NULL,
    account_id       varchar(64)  NOT NULL,
    display_name     varchar(100) NOT NULL,
    country          varchar(2)   NOT NULL,
    -- Encrypted. Null once the store has ended the login.
    session          varchar,
    renew_at         timestamp with time zone NOT NULL,
    last_checked_at  timestamp with time zone,
    claims_mobile    boolean NOT NULL DEFAULT false,
    claims_discounts boolean NOT NULL DEFAULT false,
    PRIMARY KEY (user_id, store),
    UNIQUE (store, account_id)
);

CREATE TABLE store_claims (
    user_id     varchar(36)  NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    store       varchar(20)  NOT NULL,
    offer_id    varchar(64)  NOT NULL,
    title       varchar(200) NOT NULL,
    state       varchar      NOT NULL,
    detail      varchar      NOT NULL,
    -- The store has refused or not confirmed it, so LootPanel only looks whether the user has claimed it.
    only_look   boolean      NOT NULL,
    tried_at    timestamp with time zone NOT NULL,
    next_try_at timestamp with time zone NOT NULL,
    PRIMARY KEY (user_id, store, offer_id)
);

INSERT INTO store_accounts (user_id, store, account_id, display_name, country, session, renew_at, last_checked_at)
SELECT user_id, 'EPIC', epic_id, display_name, country, session, renew_at, last_checked_at FROM epic_accounts;

INSERT INTO store_claims (user_id, store, offer_id, title, state, detail, only_look, tried_at, next_try_at)
SELECT user_id, 'EPIC', offer_id, title, state, detail, only_look, tried_at, next_try_at FROM epic_claims;

DROP TABLE epic_claims;
DROP TABLE epic_accounts;
