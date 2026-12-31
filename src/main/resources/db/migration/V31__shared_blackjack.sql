-- The Daily Code is gone. Its experience stays in game_rewards.
DROP TABLE lock_guesses;
DROP TABLE daily_locks;

-- Whoever was in the middle of a round gets the bet back.
UPDATE users SET coins = coins + (
    SELECT CAST(REGEXP_SUBSTR(state, '"bet":([0-9]+)', 1, 1, '', 1) AS bigint)
    FROM blackjack_rounds WHERE user_id = users.id
) WHERE id IN (SELECT user_id FROM blackjack_rounds WHERE state LIKE '%"result":null%');
DROP TABLE blackjack_rounds;

-- One table for all users. Cards are separated by spaces, there are none while the seat waits for the next round.
CREATE TABLE blackjack_seats (
    user_id   varchar(36) PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    bet       bigint  NOT NULL,
    cards     varchar NOT NULL,
    done      boolean NOT NULL,
    placed_at timestamp with time zone NOT NULL
);

-- The round that is being played, at most one row.
CREATE TABLE blackjack_round (
    deck     varchar NOT NULL,
    dealer   varchar NOT NULL,
    moved_at timestamp with time zone NOT NULL
);
