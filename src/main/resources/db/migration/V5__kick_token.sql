-- Session of a user on Kick, for miners that are not logged in with the app on the phone.
ALTER TABLE miner_instances ADD COLUMN kick_token varchar;
