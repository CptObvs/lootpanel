## Why

Epic refused even correct captchas in the login browser. Codes from Prime Gaming expire unnoticed. A notification opened the list instead of the bot, and could only be turned off as a whole. Free DLCs were missing from the list of free games.

## What Changes

- The login browser has WebGL, like the browser of the bot
- One reminder for each code that is still open after three days
- A notification opens its bot, and each kind has a switch
- The list of free games also has DLCs and extras
- The page of each bot links its project

## Capabilities

### New Capabilities

### Modified Capabilities

- `games-claimer`: reminder for codes, WebGL in the login browser
- `server-care`: kinds of notifications
- `web-app`: extras in the list, link to the project

## Impact

Both repositories. New endpoint `/account/notifications`, new field `kind` in `/giveaways`, migration 16. Games bots use the new login browser after the next start.
