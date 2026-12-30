-- Games between two users. What is hidden from the players is in "state", so only the server may read it.
CREATE TABLE duels (
    id            varchar(36) PRIMARY KEY,
    game          varchar     NOT NULL,
    challenger_id varchar(36) NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    opponent_id   varchar(36) NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    state         varchar     NOT NULL,
    status        varchar     NOT NULL,
    winner_id     varchar(36),
    -- Game and players while it is open, so that two users cannot have the same game open twice
    open_pair     varchar UNIQUE,
    changed_at    timestamp with time zone NOT NULL
);
CREATE INDEX duels_challenger_id ON duels (challenger_id);
CREATE INDEX duels_opponent_id ON duels (opponent_id);

-- One reward per user, day and source: a game against someone, or the lock.
CREATE TABLE game_rewards (
    user_id varchar(36) NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    day     date        NOT NULL,
    source  varchar     NOT NULL,
    xp      integer     NOT NULL,
    PRIMARY KEY (user_id, day, source)
);

CREATE TABLE daily_locks (
    day  date PRIMARY KEY,
    code varchar NOT NULL
);

CREATE TABLE lock_guesses (
    user_id varchar(36) NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    day     date        NOT NULL,
    number  integer     NOT NULL,
    guess   varchar     NOT NULL,
    PRIMARY KEY (user_id, day, number)
);
