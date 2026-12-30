-- An account at a store belongs to a bot, which claims there while it is switched on.
ALTER TABLE miner_instances ADD COLUMN epic_discounts boolean;
UPDATE miner_instances SET epic_discounts = false WHERE miner_type = 'GamesClaimer';
-- Running containers still visit all stores.
UPDATE miner_instances SET settings_changed_at = CURRENT_TIMESTAMP
WHERE miner_type = 'GamesClaimer' AND status <> 'STOPPED' AND ('EPIC' = ANY (stores) OR 'GOG' = ANY (stores));

-- Whoever has only used LootPanel's own claimer gets a bot for it, which starts by itself. Users have one at most,
-- so its id can be theirs.
INSERT INTO miner_instances (id, user_id, miner_type, status, streamers, stores, search_on_start, steam_dlcs,
    steam_search, epic_dlcs, epic_android, epic_ios, epic_discounts, microsoft_dlcs, login_minutes, created_at,
    retry_at)
SELECT users.id, users.id, 'GamesClaimer', 'STOPPED', CAST(ARRAY[] AS varchar ARRAY), CAST(ARRAY[] AS varchar ARRAY),
    false, false, true, false,
    EXISTS (SELECT 1 FROM store_accounts WHERE user_id = users.id AND claims_mobile),
    EXISTS (SELECT 1 FROM store_accounts WHERE user_id = users.id AND claims_mobile),
    false, false, 30, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM users
WHERE id IN (SELECT user_id FROM store_accounts)
    AND id NOT IN (SELECT user_id FROM miner_instances WHERE miner_type = 'GamesClaimer');

CREATE TABLE bot_accounts (
    instance_id  varchar(36)  NOT NULL REFERENCES miner_instances (id) ON DELETE CASCADE,
    store        varchar(20)  NOT NULL,
    account_id   varchar(64)  NOT NULL,
    display_name varchar(100) NOT NULL,
    country      varchar(2)   NOT NULL,
    -- Encrypted. Null once the store has ended the login.
    session      varchar,
    renew_at     timestamp with time zone NOT NULL,
    PRIMARY KEY (instance_id, store),
    UNIQUE (store, account_id)
);

CREATE TABLE bot_claims (
    instance_id varchar(36)  NOT NULL REFERENCES miner_instances (id) ON DELETE CASCADE,
    store       varchar(20)  NOT NULL,
    offer_id    varchar(64)  NOT NULL,
    title       varchar(200) NOT NULL,
    state       varchar      NOT NULL,
    detail      varchar      NOT NULL,
    -- The store has refused or not confirmed it, so LootPanel only looks whether the user has claimed it.
    only_look   boolean      NOT NULL,
    tried_at    timestamp with time zone NOT NULL,
    next_try_at timestamp with time zone NOT NULL,
    PRIMARY KEY (instance_id, store, offer_id)
);

-- Of several bots, the oldest one gets the accounts.
CREATE TABLE first_bots AS
SELECT user_id, min(id) AS id FROM miner_instances
WHERE miner_type = 'GamesClaimer' AND created_at = (
    SELECT min(other.created_at) FROM miner_instances other
    WHERE other.user_id = miner_instances.user_id AND other.miner_type = 'GamesClaimer'
)
GROUP BY user_id;

INSERT INTO bot_accounts (instance_id, store, account_id, display_name, country, session, renew_at)
SELECT first_bots.id, store, account_id, display_name, country, session, renew_at
FROM store_accounts JOIN first_bots ON first_bots.user_id = store_accounts.user_id;

INSERT INTO bot_claims (instance_id, store, offer_id, title, state, detail, only_look, tried_at, next_try_at)
SELECT first_bots.id, store, offer_id, title, state, detail, only_look, tried_at, next_try_at
FROM store_claims JOIN first_bots ON first_bots.user_id = store_claims.user_id;

UPDATE miner_instances SET stores = stores || CAST(ARRAY['EPIC'] AS varchar ARRAY)
WHERE id IN (SELECT instance_id FROM bot_accounts WHERE store = 'EPIC') AND NOT ('EPIC' = ANY (stores));
UPDATE miner_instances SET stores = stores || CAST(ARRAY['GOG'] AS varchar ARRAY)
WHERE id IN (SELECT instance_id FROM bot_accounts WHERE store = 'GOG') AND NOT ('GOG' = ANY (stores));

UPDATE miner_instances SET epic_discounts = true
WHERE id IN (
    SELECT first_bots.id FROM first_bots JOIN store_accounts ON store_accounts.user_id = first_bots.user_id
    WHERE claims_discounts
);

DROP TABLE first_bots;
DROP TABLE store_claims;
DROP TABLE store_accounts;
