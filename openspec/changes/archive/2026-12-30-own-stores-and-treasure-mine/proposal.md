## Why

Claiming at Epic without a bot works: one login, and new games arrive by themselves. Users want the same for other stores. The community also asked for an incremental game around coins.

## What Changes

- LootPanel claims the giveaways of GOG like those of Epic, after one login.
- Epic accounts can also claim the weekly games for phones and everything at 100% off.
- One panel shows all stores where LootPanel claims itself, and says that it runs by itself.
- A treasure mine: open chests, buy tools and helpers, move on to a new mine for stars.

## Impact

- Specs: `epic`, `gog`, `treasure-mine`
- Backend: packages `store`, `epic`, `gog`, `mine`, migrations V23 and V24
- Web app: `store-offers`, `features/mine`
