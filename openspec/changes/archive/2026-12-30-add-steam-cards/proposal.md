## Why

Many users own Steam games whose trading cards they never collected. ArchiSteamFarm does that without a screen and fits the way LootPanel runs bots.

## What Changes

- New kind of bot for Steam trading cards, for one Steam account each
- Login with a QR code and the Steam app, so LootPanel never sees a password
- The owner chooses the games, their order and how the account appears, and can pause the bot to play
- A warning before the bot is created, because Steam forbids automation

## Capabilities

### New Capabilities

- `steam-cards`: collect trading cards on Steam

### Modified Capabilities

- `bot-isolation`: the login of the Steam bot is encrypted

## Impact

Both repositories. Migration V15, endpoints below `/instances/{id}/steam`, new image `STEAM_DOCKER_IMAGE`.
