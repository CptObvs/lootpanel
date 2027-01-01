ALTER TABLE miner_instances ADD COLUMN lightweight boolean;
UPDATE miner_instances SET lightweight = false WHERE miner_type = 'TwitchPointsMiner';
