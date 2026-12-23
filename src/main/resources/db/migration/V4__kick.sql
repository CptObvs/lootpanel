-- Games whose drops a Kick miner collects. Empty means all.
ALTER TABLE miner_instances ADD COLUMN games varchar ARRAY DEFAULT CAST(ARRAY[] AS varchar ARRAY) NOT NULL;

-- Drops that a Kick miner has claimed. It only tells them in its output.
CREATE TABLE claimed_drops (
    instance_id varchar(36)              NOT NULL REFERENCES miner_instances (id) ON DELETE CASCADE,
    claimed_at  timestamp with time zone NOT NULL,
    reward      varchar                  NOT NULL,
    campaign    varchar                  NOT NULL,
    game        varchar                  NOT NULL,
    PRIMARY KEY (instance_id, claimed_at, reward)
);
