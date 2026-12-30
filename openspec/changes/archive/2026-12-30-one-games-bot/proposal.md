## Why

Whoever starts the games bot expects it to claim everywhere. Epic and GOG had rows, switches and logins of their own next to it.

## What Changes

- The accounts at Epic and GOG belong to the games bot. Its switch, login page and list cover all stores.
- LootPanel claims at Epic and GOG itself while the bot is on, the bot's browser at the other stores.
- Accounts that are already connected move to a games bot, which is created if there is none.
- **BREAKING**: `/stores/…` becomes `/instances/{id}/stores/…`.

## Impact

- `store`, `bot`, `instance`, `results` in the backend, migration V25
- Bots page, login page and store settings in the web app
