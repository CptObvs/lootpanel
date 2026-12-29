-- When a bot that has failed starts again by itself, and how often it has already done so.
ALTER TABLE miner_instances ADD COLUMN retry_at timestamp with time zone;
ALTER TABLE miner_instances ADD COLUMN retries integer DEFAULT 0 NOT NULL;
