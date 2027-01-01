ALTER TABLE miner_instances DROP COLUMN search_on_start;
-- So that the buyer finds the game, too.
ALTER TABLE shop_purchases ADD COLUMN url VARCHAR(300);
