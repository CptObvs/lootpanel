-- Points bots can wait until one of their streamers is live, like Kick bots for drops.
ALTER TABLE miner_instances ADD COLUMN live_only boolean;
UPDATE miner_instances SET live_only = false WHERE miner_type = 'TwitchPointsMiner';
