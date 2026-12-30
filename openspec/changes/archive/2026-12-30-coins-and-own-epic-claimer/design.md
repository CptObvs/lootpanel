## Decisions
- **Epic instead of the other bots.** Twitch and Kick check whether a real browser asks. The interface of Epic's launcher needs none, so there is nothing to disguise.
- **The user brings back the address of the login.** Epic only sends the code to a page on the own computer. LootPanel checks the address and never opens it.
- **A claim counts once the game is in the library.** The answer of the shop alone is not reliable, and a lost answer must not lead to a second try right away.
- **One account after the other**, one try per game, an hour of silence when Epic wants fewer requests.
- **Coins equal experience for games and chests**, so there is one rule to explain. Bots pay by the hour, for at most five.
- **The server deals the cards** and only sends what the player may see.
- **One request to Twitch for all bots.** Without an answer everything stays as it is.

## Risks
- Nothing of Epic's interface is documented. If it changes, the link and the Games Claimer still work.
- Epic does not provide for this. Users have to confirm that.
