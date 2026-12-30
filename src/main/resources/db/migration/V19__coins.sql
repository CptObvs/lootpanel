-- Coins are earned in LootPanel and only worth something here. Those who are there already
-- start with a few, but not new accounts, otherwise a second one would pay off.
ALTER TABLE users ADD COLUMN coins bigint DEFAULT 0 NOT NULL;
UPDATE users SET coins = 200;
ALTER TABLE users ADD COLUMN flair varchar;

-- What changed a balance, one row per user, day and source.
CREATE TABLE coin_changes (
    user_id varchar(36) NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    day     date        NOT NULL,
    source  varchar     NOT NULL,
    amount  bigint      NOT NULL,
    PRIMARY KEY (user_id, day, source)
);

-- The current or latest round of each user. The deck is in "state", so only the server may read it.
CREATE TABLE blackjack_rounds (
    user_id varchar(36) PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    state   varchar     NOT NULL
);

CREATE TABLE big_wins (
    id      varchar(36) PRIMARY KEY,
    user_id varchar(36) NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    game    varchar     NOT NULL,
    amount  bigint      NOT NULL,
    won_at  timestamp with time zone NOT NULL
);

CREATE TABLE owned_flairs (
    user_id varchar(36) NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    flair   varchar     NOT NULL,
    PRIMARY KEY (user_id, flair)
);

-- Rewards of the admins, and with a seller those that users offer. They wait for an admin first.
CREATE TABLE shop_rewards (
    id         varchar(36) PRIMARY KEY,
    title      varchar(100) NOT NULL,
    note       varchar(300) NOT NULL,
    price      bigint       NOT NULL,
    seller_id  varchar(36) REFERENCES users (id) ON DELETE CASCADE,
    approved   boolean      NOT NULL,
    created_at timestamp with time zone NOT NULL
);

-- What buyers get, for example keys. Sold ones move to the purchases.
CREATE TABLE shop_items (
    id        varchar(36) PRIMARY KEY,
    reward_id varchar(36) NOT NULL REFERENCES shop_rewards (id) ON DELETE CASCADE,
    content   varchar     NOT NULL
);
CREATE INDEX shop_items_reward_id ON shop_items (reward_id);

CREATE TABLE shop_purchases (
    id        varchar(36) PRIMARY KEY,
    user_id   varchar(36)  NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    seller_id varchar(36) REFERENCES users (id) ON DELETE SET NULL,
    title     varchar(100) NOT NULL,
    content   varchar      NOT NULL,
    price     bigint       NOT NULL,
    refunded  boolean      NOT NULL,
    bought_at timestamp with time zone NOT NULL
);
CREATE INDEX shop_purchases_user_id ON shop_purchases (user_id);
