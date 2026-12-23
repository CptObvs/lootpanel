-- The store whose login page is open instead of the bot
ALTER TABLE miner_instances ADD COLUMN login_store varchar;
ALTER TABLE miner_instances ADD COLUMN signed_in_stores varchar ARRAY DEFAULT CAST(ARRAY[] AS varchar ARRAY) NOT NULL;
