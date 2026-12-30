## Decisions

- **Pinned version 7.0.0.12:** `SteamClient` uses its API, and `latest` updates itself. Tried in a real container with the restrictions of the guard: user 10001, no capabilities, about 75 MB.
- **QR code instead of a password:** ASF only offers it with `Headless: false`. Its start script then ignores a stop, which would take 45 seconds. The script only searches the file for `"Headless": true`, so an unknown property with this text makes it react. Tested: 0.6 seconds instead of a kill.
- **Account name is required:** ASF needs it after a restart and refuses the code of another account.
- **Choice of games through the block list of ASF:** the panel tells it the unwanted games it knows. This works at once, and new games are still found. The queue of ASF would need a restart and hide everything else.
- **Collected cards are counted by the panel:** ASF has no counter. Fewer cards left means collected. That a game is done only counts when the output says so, because games leave the list for other reasons, too.
- **Nothing social:** no trades, no Steam group, no public list, offline by default.

## Risks

- The Steam Subscriber Agreement forbids automation. ASF calls bans very unlikely but does not rule them out, and advises against more than 10 accounts. So the dialog asks for a confirmation and a server has at most 10 Steam bots.
- Bots do not coordinate their logins. Many at once can make Steam block the address for a while. ASF then waits 25 minutes.
- Accounts without the Steam app cannot be used.
