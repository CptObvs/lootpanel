-- The acid mine is no longer a game of its own.
DROP TABLE acid_mine_visits;

-- Gold Rush has new worlds, skills and prices, so everybody starts again. Coins and rewards stay.
DELETE FROM mines;
DELETE FROM shared_shaft_helpers;
UPDATE shared_shaft SET layer = 1, metres = 0;
