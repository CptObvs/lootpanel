-- Browsers that show notifications of their user, see RFC 8030.
CREATE TABLE push_subscriptions (
    endpoint   varchar PRIMARY KEY,
    user_id    varchar(36) NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    public_key varchar NOT NULL,
    auth       varchar NOT NULL,
    language   varchar NOT NULL,
    created_at timestamp with time zone NOT NULL
);
CREATE INDEX push_subscriptions_user_id ON push_subscriptions (user_id);
