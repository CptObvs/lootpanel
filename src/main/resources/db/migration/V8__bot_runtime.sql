-- After how many days a bot stops by itself. NULL: never.
ALTER TABLE panel_settings ADD COLUMN bot_runtime_days integer DEFAULT 30;

ALTER TABLE miner_instances ADD COLUMN expires_at timestamp with time zone;
UPDATE miner_instances SET expires_at = CURRENT_TIMESTAMP + INTERVAL '30' DAY WHERE status <> 'STOPPED';
