-- The browser of a bot gets a captcha at every checkout of Epic, so LootPanel claims there itself or not at all.
UPDATE miner_instances SET signed_in_stores = COALESCE(
    (
        SELECT array_agg(others.store)
        FROM (
            VALUES ('PRIME'), ('GOG'), ('STEAM'), ('MICROSOFT'), ('UBISOFT'), ('ITCH'), ('INDIEGALA'), ('FANATICAL')
        ) AS others (store)
        WHERE others.store = ANY (signed_in_stores)
    ),
    CAST(ARRAY[] AS varchar ARRAY)
)
WHERE 'EPIC' = ANY (signed_in_stores);

-- What lies on the table until the wheel turns. It is paid already, so it has to survive a restart.
CREATE TABLE roulette_bets (
    user_id   varchar(36) PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    bets      varchar NOT NULL,
    stake     bigint  NOT NULL,
    ready     boolean NOT NULL,
    placed_at timestamp with time zone NOT NULL
);

CREATE TABLE roulette_spins (
    id      varchar(36) PRIMARY KEY,
    number  integer NOT NULL,
    spun_at timestamp with time zone NOT NULL
);

ALTER TABLE users ADD COLUMN name_color varchar;
CREATE TABLE owned_name_colors (
    user_id varchar(36) NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    color   varchar     NOT NULL,
    PRIMARY KEY (user_id, color)
);

-- Each one saves the streak of daily chests once.
ALTER TABLE users ADD COLUMN streak_shields integer DEFAULT 0 NOT NULL;
ALTER TABLE chat_messages ADD COLUMN loud boolean DEFAULT false NOT NULL;
