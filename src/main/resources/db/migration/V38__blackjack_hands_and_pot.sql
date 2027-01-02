-- Whoever splits has a second hand.
CREATE TABLE blackjack_hands (
    user_id   varchar(36) NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    hand      int     NOT NULL,
    bet       bigint  NOT NULL,
    cards     varchar NOT NULL,
    done      boolean NOT NULL,
    placed_at timestamp with time zone NOT NULL,
    PRIMARY KEY (user_id, hand)
);
INSERT INTO blackjack_hands (user_id, hand, bet, cards, done, placed_at)
SELECT user_id, 0, bet, cards, done, placed_at FROM blackjack_seats;
DROP TABLE blackjack_seats;

-- What lost bets leave for a blackjack among several players, always one row.
CREATE TABLE blackjack_pot (
    coins bigint NOT NULL
);
INSERT INTO blackjack_pot (coins) VALUES (0);
