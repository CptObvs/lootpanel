-- When the user last used the panel, to within a few minutes.
ALTER TABLE users ADD COLUMN last_seen_at timestamp with time zone;

CREATE TABLE chat_messages (
    id      varchar(36) PRIMARY KEY,
    user_id varchar(36) NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    message varchar(300) NOT NULL,
    sent_at timestamp with time zone NOT NULL
);
CREATE INDEX chat_messages_sent_at ON chat_messages (sent_at);

-- Everyone can open one chest a day.
CREATE TABLE opened_chests (
    user_id varchar(36) NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    day     date        NOT NULL,
    xp      integer     NOT NULL,
    PRIMARY KEY (user_id, day)
);
