## Decisions
- `twitch-points.py` writes the watched streams and the campaign in the form of the drops miner, so one reader fits both. Forks that do not tell simply show nothing.
- The script counts as current if all its fixed parts are in the file of the bot. What differs between bots is only the values in between.
- Talents and the team bonus are calculated by the server and are part of the values that the browser already knows.
