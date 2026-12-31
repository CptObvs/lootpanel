-- Campaigns of games without a link to Twitch that the owner of a bot was told about, each only once.
CREATE TABLE told_campaigns (
    instance_id varchar(36) NOT NULL REFERENCES miner_instances (id) ON DELETE CASCADE,
    campaign_id varchar(64) NOT NULL,
    PRIMARY KEY (instance_id, campaign_id)
);

-- What Steam says about games that several users own. The title is without spelling details.
-- It is not online if Steam does not know the game.
CREATE TABLE game_modes (
    title     varchar(200) PRIMARY KEY,
    is_online boolean NOT NULL
);

-- Running points miners still use the old script, which does not know the goals.
UPDATE miner_instances SET settings_changed_at = CURRENT_TIMESTAMP
WHERE status <> 'STOPPED' AND id IN (SELECT instance_id FROM points_goals);
