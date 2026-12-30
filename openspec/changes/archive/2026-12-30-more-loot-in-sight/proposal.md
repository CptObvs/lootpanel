## Why

Drops that the points bot claims were invisible, although it is the main bot. And users without a games bot did not learn what is free right now.

## What Changes

- Drops of the points bot are listed, count for levels and the leaderboard, and are reported like those of the Kick bot
- The Epic banner says what is free next
- The bots page lists the free games of all stores from GamerPower

## Capabilities

### New Capabilities

### Modified Capabilities

- `community`: drops of the points bot count
- `twitch-bots`: drops of the points bot are listed
- `server-care`: notifications about new drops
- `games-claimer`: next free game of Epic
- `web-app`: free games of all stores

## Impact

Both repositories. New endpoint `/giveaways`, new field `next` in `/epic/free-games`. No migration. Points bots record drops after their next start.
