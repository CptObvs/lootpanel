-- Account that a Steam bot collects trading cards for, in lower case. Two bots would keep logging each other out.
ALTER TABLE miner_instances ADD COLUMN steam_login varchar(64);
ALTER TABLE miner_instances ADD CONSTRAINT miner_instances_steam_login UNIQUE (steam_login);
ALTER TABLE miner_instances ADD COLUMN farming_order varchar;
ALTER TABLE miner_instances ADD COLUMN skip_refundable boolean;
ALTER TABLE miner_instances ADD COLUMN skip_unplayed boolean;
ALTER TABLE miner_instances ADD COLUMN show_online boolean;
ALTER TABLE miner_instances ADD COLUMN cards_at_once boolean;

-- Games with cards that a Steam bot has found. It forgets those that it skips or has finished.
CREATE TABLE steam_games (
    instance_id     varchar(36) NOT NULL REFERENCES miner_instances (id) ON DELETE CASCADE,
    app_id          bigint      NOT NULL,
    name            varchar     NOT NULL,
    cards_left      integer     NOT NULL,
    cards_collected integer     NOT NULL,
    PRIMARY KEY (instance_id, app_id)
);
