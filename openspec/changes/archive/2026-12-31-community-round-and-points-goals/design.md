## Decisions
- Rewards of a channel come from the public Twitch API without a login. LootPanel never redeems anything.
- A points bot is judged as a whole, because Twitch only counts two streams and single streamers stand still for good reasons.
- Finished layers of the shared shaft are paid when a helper opens the game, inside the transaction of that user. Paying all helpers at once could deadlock.
- Being on the page gives experience but no coins, because ad networks forbid rewarding visits.
- The landing page is static HTML from Caddy. Everything else is behind the login, so rendering the app in advance would gain nothing.
