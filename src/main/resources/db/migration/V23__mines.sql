-- The treasure mine of each user. The rules are in the code, "state" is JSON.
CREATE TABLE mines (
    user_id    varchar(36) PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    state      varchar     NOT NULL,
    best_depth integer     NOT NULL
);
