-- When new Games Claimers look for games. NULL: in the interval. Epic Games changes its offers at 17:00.
ALTER TABLE panel_settings ADD COLUMN games_daily_at time DEFAULT '18:00';

-- Bots that exist keep looking at each start.
ALTER TABLE miner_instances ADD COLUMN search_on_start boolean;
UPDATE miner_instances SET search_on_start = true WHERE login_minutes IS NOT NULL;
