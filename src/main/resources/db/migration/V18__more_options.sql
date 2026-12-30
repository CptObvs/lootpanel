-- More options for bots. Existing ones keep doing what they did before.
ALTER TABLE miner_instances ADD COLUMN subscribed_first boolean;
UPDATE miner_instances SET subscribed_first = false WHERE miner_type = 'TwitchPointsMiner';

ALTER TABLE miner_instances ADD COLUMN unlinked_campaigns varchar;
ALTER TABLE miner_instances ADD COLUMN skip_subscriptions boolean;
ALTER TABLE miner_instances ADD COLUMN claim_challenges boolean;
UPDATE miner_instances SET unlinked_campaigns = 'INCLUDE', skip_subscriptions = false, claim_challenges = true
WHERE miner_type = 'KickDropsMiner';

ALTER TABLE miner_instances ADD COLUMN claim_games boolean;
ALTER TABLE miner_instances ADD COLUMN claim_extras boolean;
ALTER TABLE miner_instances ADD COLUMN status_text varchar(60);
UPDATE miner_instances SET claim_games = false, claim_extras = false WHERE miner_type = 'SteamCardFarmer';

-- What a Steam bot has added to the library of its owner, or has tried to.
CREATE TABLE steam_claims (
    instance_id varchar(36) NOT NULL REFERENCES miner_instances (id) ON DELETE CASCADE,
    package_id  bigint      NOT NULL,
    app_id      bigint      NOT NULL,
    title       varchar     NOT NULL,
    state       varchar     NOT NULL,
    detail      varchar     NOT NULL,
    tried_at    timestamp with time zone NOT NULL,
    PRIMARY KEY (instance_id, package_id)
);

ALTER TABLE users ADD COLUMN on_leaderboard boolean DEFAULT true NOT NULL;

-- Bots no longer write to Discord themselves. LootPanel does, and what about is chosen per user.
ALTER TABLE miner_instances DROP COLUMN login_messages;
