-- Games whose owner of a bot was told to claim them without LootPanel, each only once.
CREATE TABLE told_offers (
    instance_id varchar(36) NOT NULL REFERENCES miner_instances (id) ON DELETE CASCADE,
    store       varchar(20) NOT NULL,
    offer_id    varchar(64) NOT NULL,
    PRIMARY KEY (instance_id, store, offer_id)
);

-- Those that a store has refused were told at once.
INSERT INTO told_offers (instance_id, store, offer_id)
SELECT instance_id, store, offer_id FROM bot_claims
WHERE state = 'OPEN' AND only_look AND detail <> 'unconfirmed';

-- Running points miners still use the old script.
UPDATE miner_instances SET settings_changed_at = CURRENT_TIMESTAMP
WHERE miner_type = 'TwitchPointsMiner' AND status <> 'STOPPED';
