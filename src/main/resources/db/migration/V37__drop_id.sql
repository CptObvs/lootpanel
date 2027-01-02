-- The id of the drop at Twitch. Two bots with the same account tell the same drop.
ALTER TABLE claimed_drops ADD COLUMN drop_id varchar;
