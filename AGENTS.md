# LootPanel – backend

For people and agents who work on this code. What LootPanel does and how to install it is in the [README](README.md).

There are two repositories, which only fit together in the same version: this backend and the web app [lootpanel-web](https://github.com/CptObvs/lootpanel-web).

## Commands

```bash
./gradlew check                    # tests and code style, needs JDK 25 and a running Docker
./gradlew test --tests '*InstanceTest'
./gradlew ktlintFormat             # fixes the code style
./gradlew bootRun --args=--spring.profiles.active=local   # http://127.0.0.1:8000/api, login admin/admin, no database
```

`./gradlew check` has to pass before every commit. Compiler warnings are errors.

Commits and docs are written in English. Commits follow [Conventional Commits](https://www.conventionalcommits.org), for example `feat: add store filter`.

## Structure

- Packages by feature ([list](docs/development.md#packages)), in each one controller → service (interface) → ServiceImpl → repository.
- **Read [docs/decisions.md](docs/decisions.md) before you propose something,** and add new decisions there.
- Requests and responses are data classes of their own, not entities. Exceptions: `PointsSettings`, `ClaimSettings`, `SteamSettings`, `KickSettings` and `SettingsDto` are both.
- The API speaks snake_case. Enums with names in the API implement `NamedValue`.
- What can change at runtime belongs into `settings` (Admin → Rules). `.env` is only for what has to be known before the start.
- Publish `InstanceChanged` after changing a bot, otherwise the web app does not update. Watchers of a running bot use `InstanceUpdates` instead, because their copy may be outdated.
- Error texts are English. The web app translates them under `server` in `i18n/de.ts`.
- Images in `docs/media` only show invented streamers and games.

## OpenSpec

`openspec/specs` says in short what LootPanel does, for both repositories. Update it with every change that users notice:

```bash
npm install -g @fission-ai/openspec
openspec new change add-something   # write proposal, design, tasks and the changed specs
openspec validate --all
openspec archive add-something      # when it is built, takes over the specs
```

## Common tasks

**Change the database:** add a file with the next number to `src/main/resources/db/migration`. Never change an existing one, otherwise Flyway does not start anywhere. The SQL also has to work with H2 (`LocalProfileTest`).

**Change the API:** copy `/api/openapi.json` into the web app and run `npm run gen-api` there.

**Setting for a bot:** a field in `PointsSettings`, `ClaimSettings`, `KickSettings` or `SteamSettings`, its column in a migration, its use in the `prepare` chain of the bot (`bot/`), then the form in the web app.

**New kind of bot:** a constant in `BotType`, a class in `bot/` that implements `Bot` or `BrowserBot`, and its image in `AppProperties` and `application.yml`. In the web app, `miner-types.ts` and `i18n`.

**Lightweight points miner:** in `bots/points`, written in [Blood](https://github.com/anomalyco/blood), see its [README](bots/points/README.md). `TwitchPointsBot` chooses the image by the setting `lightweight`. It writes the same files as `twitch-points.py`, so change both.

**Read something from a running bot:** implement `InstanceWatcher`. Read files of bots only with `BotFiles.readJson`.

**New store for the Games Claimer:** a constant in `GameStore` with the name from `STORES` of the bot, the one from its output, the login page and the browser profile. `StoreLogins` reads from the output which store waits for a login. In the web app, `stores.ts`.

**Claiming without a browser:** `BrowserStores` says which stores need the container, `StoreClaimer` does the others while the bot is on.
- `EpicClient` and `GogClient` speak like the launchers, `SteamStoreClient` like the website. Nothing of that is documented. If one fails, look at the answer first. Only status and reasons are logged, never contents.
- Never bypass a captcha. The user gets the link instead.
- A new store implements `OwnStore`, if it has a login for programs. Set `needsBrowser = false` in `GameStore` and `isDirect` in `stores.ts`.

**Bots that sleep:** `SleepSchedule` decides for the Games Claimer and the drops bot, `KickSchedule` and `LiveSchedule` for the others, all through `PowerSaver`. `WakeTimes` knows when one looks again. `PerRun` keeps what a bot has told while it sleeps.

**Gold Rush (`mine`):** prices and values are in `Mine`. The browser calculates between two answers and while offline (`mine-game.ts`), but the server has the last word. A talent of a helper is in `MineHelper`, its amount for the texts in `mine-look.ts`. A relic is in `MineRelic`, a goal in `MineGoal`. A skill is a line in `MinePerk`, a reward one in `MineReward`, plus name and image in the web app. The worlds are only there, in `mine-look.ts`, and their pictures in `public/mine`.

**Something gives coins:** a value in `CoinSource` and a line in `GROUPS` in `coin-panel.ts`. Take coins only with `Coins.spend` in the same transaction.

**New role:** a line in `UserRole` with its permissions. In the web app, its name under `roles` in `i18n` and a choice in the user list, which only switches between admin and user so far. Code always asks for permissions (`user.can(…)`), never for roles.

**Landing page:** two HTML files in `public/landing` of the web app, served by its `Caddyfile` if `PUBLIC_URL` is set. Placeholders are in `[[ ]]`. Change both languages.

## Upgrading the bots

| Bot | Before a new version |
|---|---|
| Kick (fixed version) | `KickClient` uses its API, `KickDropsWatcher` reads its output, and Lurkloot 2.0 changes both. Check login, list of games and claimed drops. |
| Steam (fixed version) | `SteamClient` uses the API of ArchiSteamFarm. Check login, pause, skipping games and a quick stop, which depends on an entry in `ASF.json` that `SteamBot` explains. |
| Twitch points (`latest`) | `twitch-points.py` has to work with the original and its forks, so only use what all of them know. It hooks into `claim_drop` to note drops. Check that new drops appear in the list. |
| Lightweight points (own) | Blood is fixed in its `Dockerfile` and changes with every version. Check login, points and drops. The hashes of the questions to Twitch are those of the Python miner. |
| Twitch drops (`latest`) | `DropsMinerClient` uses its API. Check that drops are reported, unlinked games are named, and a channel can be chosen. |

## Security

- Only the guard (`GuardServer`, container `guard`) has the Docker socket. `DockerRules` says what it allows, `DockerRunArguments` what is fixed. **Never loosen them to make a feature easier.** A new Docker call needs a `GuardOperation` with a check of its own.
- Bots and backend run as user 10001. The one exception is the Twitch drops miner, root with five capabilities, because its login browser does not start otherwise. `DockerRules.userOf` decides that by the image, the backend cannot ask for it.
- Only the guard writes to the folders of the bots (`BotFolders`), and only it reads the folder of a drops miner.
- Every bot has its own network (`BotNetworks`). Never put two into the same one, `enable_icc=false` does not work on every server.
- The web UIs of the bots are only on `BOT_UI_PORT`, never at the address of the panel (`BotUiAccess`, `Caddyfile`). Their scripts could read the login from `localStorage` otherwise.
- Only the owner may open the web UI of a bot, not even an admin.
- Folders of bots that no longer exist are only set aside (`setFolderAside`), never deleted at once.
- Everything from a bot is untrusted: files, output, web UI, addresses. Follow no links in its folders and limit sizes.
- Put input of users into `twitch-points.py` only as JSON.
- Never log or commit credentials. `.env` and `data` are in `.gitignore`.

## Release a version

1. Set the same number in both repositories: `build.gradle.kts` here, `package.json`, its lockfile and `openapi.json` in the web app.
2. Push and wait until both CI runs are green.
3. In both, run `git tag -a v1.2.3 -F notes.md --cleanup=verbatim` and push the tag. CI builds the images `1.2.3` and creates the release with this text.

## On a server

- Installations are usually in `/opt/lootpanel` and use finished images. **Every push to `main` builds and publishes new ones** (`.github/workflows/ci.yml`). Clone both repositories elsewhere for development.
- Make a backup before you change anything (Admin → Server). Never delete `data` or the volume `postgres-data`.
- Never rewrite the history of `main`, updates use `--ff-only`.

```bash
cd /opt/lootpanel
sudo docker compose ps
sudo docker compose logs -f api
sudo docker compose logs guard                   # what the guard refused
sudo docker compose exec db psql -U lootpanel    # database
sudo docker ps --filter name=miner-              # the bots
sudo docker compose pull && sudo docker compose up -d   # update
```

## Not yet tested with real accounts

Checked so far: Steam login with a QR code and a collected card, and Epic connected, a game claimed, login still valid after some hours.

Twitch:

- [ ] Login of the points miner, then points and “Live” on its page
- [ ] A drop that the points miner claims, in the list of the bot
- [ ] Points bot that only runs while somebody is live
- [ ] A savings goal that is reached: the message, and the bot moves on to other streamers
- [ ] The message when a points bot earns nothing
- [ ] “Subscriptions first”
- [ ] The lightweight points miner: login, points, a watch streak, a claimed drop, and its memory after a day
- [ ] Login in the drops miner, a claimed drop in the list and as a message
- [ ] “Watching now” of both Twitch bots, and choosing a channel for the drops bot
- [ ] Hint for a chosen game that is not linked. Also the size of `/api/campaigns`: above 8 MB there is no hint, only a warning in the log

Kick and Steam:

- [ ] Kick login with the app and with a token, then the suggested games, a claimed drop and the settings
- [ ] Pausing the Steam bot, and a free game that it adds

Games Claimer:

- [ ] Logins to the stores and a claimed game, also DLCs and games for phones
- [ ] Epic login by confirming, then a claimed game, login still valid after some hours
- [ ] Games for phones and 100% discounts at Epic
- [ ] GOG: does it accept the login of Galaxy when claiming? If not, the log says “GOG answers” or “GOG refuses”
- [ ] Steam login with the app, then a claimed game, login still valid after some days
- [ ] Prime: does the login survive that the container only exists while it searches?

Server and devices:

- [ ] Message at Discord, notification on an Android phone and an iPhone
- [ ] The installed app on both: icon, start screen, shortcuts, start without a connection
- [ ] HTTPS certificate with an own domain
- [ ] Second port for the web UIs of the bots behind Apache
- [ ] Separate network with `docker-network/setup.sh` and a web server in front
- [ ] Shared blackjack table with several real players
