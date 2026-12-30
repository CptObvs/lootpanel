## Decisions
- Turns are stored, not live connections: friends are rarely online at the same time. An event tells the browser of the other player.
- The server keeps the board. A player only gets what they may see, so looking at the network traffic does not help.
- Experience from games is limited to 30 a day and counts once a day per game and opponent, so playing with a second account does not pay.
- A duel that nobody touches for three days is lost by the player whose turn it is. If the opponent never played, it is cancelled.
- Free Steam games are found in Steam's own search and store API and added with ArchiSteamFarm's `addlicense`. Off by default, one try per check, a failed one again after six hours. A try is saved first, so that a lost answer cannot be mistaken for a game the user already had.
- LootPanel already reports missing logins on every channel. Therefore the Games Claimer gets no webhook any more, and its switch is gone.
- Turning on push is offered once per browser on the page with the bots, and can be closed for good.
