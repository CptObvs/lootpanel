-- Each store has its own options instead of one for all of them.
ALTER TABLE miner_instances ADD COLUMN steam_dlcs boolean;
ALTER TABLE miner_instances ADD COLUMN steam_search boolean;
ALTER TABLE miner_instances ADD COLUMN epic_dlcs boolean;
ALTER TABLE miner_instances ADD COLUMN epic_android boolean;
ALTER TABLE miner_instances ADD COLUMN epic_ios boolean;
ALTER TABLE miner_instances ADD COLUMN microsoft_dlcs boolean;
UPDATE miner_instances SET
    steam_dlcs = claim_dlcs,
    steam_search = true,
    epic_dlcs = claim_dlcs,
    epic_android = claim_mobile_games,
    epic_ios = claim_mobile_games,
    microsoft_dlcs = claim_dlcs
WHERE claim_dlcs IS NOT NULL;
ALTER TABLE miner_instances DROP COLUMN claim_dlcs;
ALTER TABLE miner_instances DROP COLUMN claim_mobile_games;
