-- More options for bots. Existing ones keep doing what they did before.
ALTER TABLE miner_instances ADD COLUMN community_goals boolean;
ALTER TABLE miner_instances ADD COLUMN bet_max_users integer;
UPDATE miner_instances SET community_goals = false, bet_max_users = 800 WHERE bet_percent IS NOT NULL;
ALTER TABLE miner_instances ADD COLUMN skip_games boolean DEFAULT false NOT NULL;
ALTER TABLE miner_instances ADD COLUMN drops_order varchar DEFAULT 'ENDING_SOONEST' NOT NULL;
