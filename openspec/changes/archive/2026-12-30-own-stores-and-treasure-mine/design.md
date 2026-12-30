## Decisions

- **One claimer, one class per store.** `StoreClaimer` knows accounts, renewing, pauses and messages. A store implements `OwnStore`.
- **GOG with the login of Galaxy.** GOG's website claims with a bearer token. Whether it takes the one of Galaxy is not proven, so the claimer tries both of GOG's hosts and otherwise leaves the game to the user.
- **Extras are off at first.** Discounts are mostly small games. A refused extra sends no message.
- **An edition counts as owned only with everything in it.** Before, owning the game was enough to skip it.
- **The mine has its own gold.** Clicking must not devalue the shop, so chests pay at most 20 coins a day.
- **The server counts.** The browser only predicts what happens between two answers.

## Not done

Prime Gaming, itch.io, IndieGala, Ubisoft, Microsoft and Fab, see `docs/entscheidungen.md`.
