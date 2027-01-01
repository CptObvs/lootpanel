## Decisions
- `PowerSaver` already stopped and started Kick and points bots, so it now does it for all. The end of a search is read from the output of the bot.
- The next search follows from the last start and the schedule, without a column of its own.
- Steam replaces the code of a login every 25 seconds, so each check of the login answers with the current address.
- The strength of a mine follows from the number of mines, which was already counted. Nobody has to start again.

## Risks
- The website of Steam is not documented and may change. Then the bot says that it needs a login or that a game failed.
- Stores may ask for a login more often, because the browser starts anew for each search. Its profile stays.
