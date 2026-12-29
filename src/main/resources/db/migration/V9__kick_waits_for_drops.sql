-- Kick miners only run while there are drops for them, and start again by themselves.
ALTER TABLE miner_instances ADD COLUMN drops_only boolean DEFAULT true NOT NULL;
ALTER TABLE miner_instances ADD COLUMN waits_for_drops boolean DEFAULT false NOT NULL;
