-- A word next to the name, for one day.
ALTER TABLE users ADD COLUMN badge varchar;
ALTER TABLE users ADD COLUMN badge_until timestamp with time zone;

-- At most one bot per user.
ALTER TABLE miner_instances ADD COLUMN pinned boolean DEFAULT false NOT NULL;

-- What all users dig together. One row: the layer they are in, and how far.
CREATE TABLE shared_shaft (
    layer  integer NOT NULL,
    metres bigint  NOT NULL
);
INSERT INTO shared_shaft (layer, metres) VALUES (1, 0);

-- Who has helped with which layer, and whether they have their reward for it.
CREATE TABLE shared_shaft_helpers (
    layer    integer     NOT NULL,
    user_id  varchar(36) NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    metres   bigint      NOT NULL,
    rewarded boolean     DEFAULT false NOT NULL,
    PRIMARY KEY (layer, user_id)
);
CREATE INDEX shared_shaft_helpers_user ON shared_shaft_helpers (user_id);

-- LootPanel claims at Epic itself, and only games.
ALTER TABLE miner_instances DROP COLUMN epic_dlcs;
