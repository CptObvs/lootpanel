-- What users have turned off.
ALTER TABLE users ADD COLUMN muted_notifications varchar ARRAY DEFAULT CAST(ARRAY[] AS varchar ARRAY) NOT NULL;

-- Codes that their owner was reminded of, once each.
CREATE TABLE reminded_codes (
    instance_id varchar(36) NOT NULL REFERENCES miner_instances (id) ON DELETE CASCADE,
    code        varchar     NOT NULL,
    PRIMARY KEY (instance_id, code)
);
