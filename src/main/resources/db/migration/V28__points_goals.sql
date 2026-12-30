-- A reward of a channel that the owner of a bot saves channel points for. One per streamer, whose name is in lower case.
CREATE TABLE points_goals (
    instance_id varchar(36) NOT NULL REFERENCES miner_instances (id) ON DELETE CASCADE,
    streamer    varchar     NOT NULL,
    title       varchar,
    cost        bigint      NOT NULL,
    reached     boolean     DEFAULT false NOT NULL,
    PRIMARY KEY (instance_id, streamer)
);
