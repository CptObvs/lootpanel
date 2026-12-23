BEGIN TRANSACTION;
CREATE TABLE alembic_version (
	version_num VARCHAR(32) NOT NULL, 
	CONSTRAINT alembic_version_pkc PRIMARY KEY (version_num)
);
INSERT INTO "alembic_version" VALUES('0006_limit_ip_tracking');
CREATE TABLE banned_ips (
            id TEXT NOT NULL,
            ip_address TEXT NOT NULL,
            banned_at DATETIME NOT NULL,
            banned_until DATETIME NOT NULL,
            hit_count INTEGER NOT NULL,
            PRIMARY KEY (id),
            UNIQUE (ip_address)
        );
CREATE TABLE connected_ips (
            ip_address TEXT NOT NULL,
            country TEXT,
            country_code TEXT,
            first_seen DATETIME NOT NULL,
            last_seen DATETIME NOT NULL,
            request_count INTEGER NOT NULL DEFAULT 1,
            PRIMARY KEY (ip_address)
        );
CREATE TABLE miner_instances (
	id VARCHAR NOT NULL, 
	user_id VARCHAR NOT NULL, 
	status VARCHAR(8) DEFAULT 'stopped' NOT NULL, 
	container_id VARCHAR, 
	port INTEGER, 
	created_at DATETIME NOT NULL, 
	last_started_at DATETIME, 
	last_stopped_at DATETIME, miner_type VARCHAR DEFAULT 'docker' NOT NULL, twitch_username VARCHAR, 
	PRIMARY KEY (id), 
	FOREIGN KEY(user_id) REFERENCES users (id)
);
CREATE TABLE registration_codes (
	id VARCHAR NOT NULL, 
	code VARCHAR NOT NULL, 
	created_at DATETIME NOT NULL, 
	expires_at DATETIME NOT NULL, 
	used_at DATETIME, 
	used_by VARCHAR, 
	created_by VARCHAR, 
	PRIMARY KEY (id), 
	FOREIGN KEY(used_by) REFERENCES users (id), 
	FOREIGN KEY(created_by) REFERENCES users (id), 
	UNIQUE (code)
);
CREATE TABLE users (
	id VARCHAR NOT NULL, 
	username VARCHAR NOT NULL, 
	password_hash VARCHAR NOT NULL, 
	role VARCHAR(5) NOT NULL, 
	created_at DATETIME NOT NULL, 
	max_invite_codes INTEGER DEFAULT '2' NOT NULL, 
	PRIMARY KEY (id), 
	UNIQUE (username)
);
CREATE UNIQUE INDEX ix_registration_codes_code ON registration_codes (code);
CREATE INDEX ix_connected_ips_last_seen_ip ON connected_ips (last_seen, ip_address);
CREATE INDEX ix_banned_ips_banned_until ON banned_ips (banned_until);
COMMIT;
