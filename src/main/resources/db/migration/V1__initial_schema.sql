CREATE TABLE users (
    id               varchar(36) PRIMARY KEY,
    username         varchar     NOT NULL UNIQUE,
    password_hash    varchar     NOT NULL,
    role             varchar     NOT NULL,
    blocked          boolean     NOT NULL DEFAULT false,
    max_bots         integer CHECK (max_bots >= 0),
    max_invite_codes integer     NOT NULL DEFAULT 2 CHECK (max_invite_codes >= 0),
    discord_webhook  varchar,
    token_version    integer     NOT NULL DEFAULT 0,
    created_at       timestamptz NOT NULL
);
COMMENT ON COLUMN users.max_bots IS 'NULL: the limit from the settings';
COMMENT ON COLUMN users.token_version IS 'Changing it logs the user out everywhere';

CREATE TABLE registration_codes (
    id         varchar(36) PRIMARY KEY,
    code       varchar     NOT NULL UNIQUE,
    created_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL,
    used_at    timestamptz,
    used_by    varchar(36) REFERENCES users (id) ON DELETE SET NULL,
    created_by varchar(36) REFERENCES users (id) ON DELETE SET NULL
);
CREATE INDEX registration_codes_created_by ON registration_codes (created_by);

CREATE TABLE miner_instances (
    id                  varchar(36) PRIMARY KEY,
    user_id             varchar(36) NOT NULL REFERENCES users (id),
    miner_type          varchar     NOT NULL,
    name                varchar,
    status              varchar     NOT NULL CHECK (status IN ('STOPPED', 'STARTING', 'RUNNING', 'STOPPING')),
    port                integer,
    last_error          varchar,
    twitch_username     varchar,
    streamers           varchar ARRAY NOT NULL,
    stores              varchar ARRAY NOT NULL,
    -- Only for points miners
    priority            varchar,
    claim_drops         boolean,
    follow_raids        boolean,
    join_chat           boolean,
    predictions         boolean,
    bet_strategy        varchar,
    bet_percent         integer,
    bet_max_points      integer,
    bet_min_balance     integer,
    -- Only for bots that claim games
    interval_hours      integer,
    daily_at            time,
    claim_dlcs          boolean,
    claim_mobile_games  boolean,
    login_minutes       integer,
    login_messages      boolean,
    created_at          timestamptz NOT NULL,
    last_started_at     timestamptz,
    last_stopped_at     timestamptz,
    settings_changed_at timestamptz
);
CREATE INDEX miner_instances_user_id ON miner_instances (user_id);

-- Claimed games that were already seen, so that each is reported once.
CREATE TABLE claimed_games (
    instance_id varchar(36) NOT NULL REFERENCES miner_instances (id) ON DELETE CASCADE,
    store       varchar     NOT NULL,
    title       varchar     NOT NULL,
    PRIMARY KEY (instance_id, store, title)
);

-- Codes that the user has ticked off.
CREATE TABLE redeemed_codes (
    instance_id varchar(36) NOT NULL REFERENCES miner_instances (id) ON DELETE CASCADE,
    code        varchar     NOT NULL,
    PRIMARY KEY (instance_id, code)
);

-- One row per day, whose first points are the last ones of the day before.
CREATE TABLE channel_points (
    instance_id  varchar(36) NOT NULL REFERENCES miner_instances (id) ON DELETE CASCADE,
    streamer     varchar     NOT NULL,
    day          date        NOT NULL,
    first_points bigint      NOT NULL,
    last_points  bigint      NOT NULL,
    PRIMARY KEY (instance_id, streamer, day)
);

CREATE TABLE banned_ips (
    id           varchar(36) PRIMARY KEY,
    ip_address   varchar     NOT NULL UNIQUE,
    banned_at    timestamptz NOT NULL,
    banned_until timestamptz NOT NULL,
    hit_count    integer     NOT NULL
);

-- What admins can change in the web app: always exactly one row.
CREATE TABLE panel_settings (
    id                    integer PRIMARY KEY CHECK (id = 1),
    max_bots_per_user     integer NOT NULL,
    bot_memory_megabytes  integer,
    games_interval_hours  integer NOT NULL,
    restart_outdated_bots boolean NOT NULL,
    backups_to_keep       integer NOT NULL,
    country_lookup        boolean NOT NULL
);
COMMENT ON COLUMN panel_settings.bot_memory_megabytes IS 'NULL: no limit';
INSERT INTO panel_settings VALUES (1, 5, 2048, 12, false, 7, false);
