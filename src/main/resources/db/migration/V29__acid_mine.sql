-- The current or latest visit of each user. What is under the stones is in "state", so only the server may read it.
CREATE TABLE acid_mine_visits (
    user_id varchar(36) PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    state   varchar     NOT NULL
);
