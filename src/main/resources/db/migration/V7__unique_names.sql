-- Names that only differ in upper and lower case belong to the same user. NULL for those that already existed twice.
ALTER TABLE users ADD COLUMN username_key varchar;
UPDATE users SET username_key = lower(username)
WHERE NOT EXISTS (SELECT 1 FROM users other WHERE lower(other.username) = lower(users.username) AND other.id < users.id);
ALTER TABLE users ADD CONSTRAINT users_username_key_unique UNIQUE (username_key);
