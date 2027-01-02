-- How many coins somebody has bet on a day, for the experience.
CREATE TABLE casino_stakes (
    user_id varchar(36) NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    day     date   NOT NULL,
    stake   bigint NOT NULL,
    PRIMARY KEY (user_id, day)
);
