## Decisions

- `BrowserStores` decides which stores the container gets. A store without an account still counts as LootPanel's own, unless the owner is logged in there in the browser of the bot from before.
- Without any such store the container only waits, so all bots start, stop and expire in the same way.
- Connecting a store that the running browser still visits restarts the bot. Everything else changes without a restart.
