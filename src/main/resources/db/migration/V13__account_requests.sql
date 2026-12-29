-- What people without a login ask the admins for.
CREATE TABLE account_requests (
    id            varchar(36) PRIMARY KEY,
    type          varchar      NOT NULL CHECK (type IN ('ACCESS', 'PASSWORD')),
    username      varchar(64)  NOT NULL,
    -- Only for access: the password of the future user
    password_hash varchar,
    -- Only for a forgotten password
    user_id       varchar(36) REFERENCES users (id) ON DELETE CASCADE,
    note          varchar(300) NOT NULL,
    created_at    timestamp with time zone NOT NULL
);
CREATE INDEX account_requests_user_id ON account_requests (user_id);
