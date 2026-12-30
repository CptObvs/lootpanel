-- The duels are gone. Their experience stays in game_rewards.
DROP TABLE duels;

-- All other kinds are kept. H2 has no array_remove.
UPDATE users SET muted_notifications = COALESCE(
    (
        SELECT array_agg(kind)
        FROM (VALUES ('GAMES'), ('DROPS'), ('CODES'), ('LOGINS'), ('BOTS'), ('SHOP'), ('ADMIN')) AS kinds (kind)
        WHERE kind = ANY (muted_notifications)
    ),
    CAST(ARRAY[] AS varchar ARRAY)
);
