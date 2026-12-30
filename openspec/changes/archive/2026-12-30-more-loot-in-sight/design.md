## Decisions

- **Hook instead of the log:** `twitch-points.py` wraps `claim_drop` of the miner and writes `data/drops.json`. The log would be easier to read but has neither campaign nor game. If the hook fails, the miner goes on claiming.
- **Same table as Kick:** `claimed_drops` ignores drops it knows, so the file can be read again and again.
- **GamerPower:** free, no key, but wants a visible link. One request per hour for the whole server and no pictures, so it learns nothing about users.

## Risks

- A new version of the miner may claim differently. It then prints that drops are not listed.
