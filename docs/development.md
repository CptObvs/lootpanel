[← LootPanel](../README.md)

# Development

The backend is written in Kotlin with Spring Boot and needs JDK 25. Rules, commands and recipes for common tasks are in [AGENTS.md](../AGENTS.md), reasons in [decisions.md](decisions.md), and what LootPanel does in [`openspec/specs`](../openspec/specs). The web app has its [own repository](https://github.com/CptObvs/lootpanel-web).

## Run it

**Quick, without a database:** log in with `admin` / `admin`. All data is gone when you stop it.

```bash
./gradlew bootRun --args=--spring.profiles.active=local   # http://127.0.0.1:8000/api
```

Then start the web app, which opens at `http://localhost:4200`. Bots only start if Docker is running, and backups do not work.

**With PostgreSQL,** data in `./data`. Backups also need `pg_dump` and `psql` 18 or newer:

```bash
docker run -d --name lootpanel-db -p 127.0.0.1:5433:5432 \
  -e POSTGRES_DB=lootpanel -e POSTGRES_USER=lootpanel -e POSTGRES_PASSWORD=lootpanel postgres:18-alpine
./gradlew bootRun
```

**As on a server,** with the guard. This needs a `.env`, see the [README](../README.md#install):

```bash
docker build -t ghcr.io/cptobvs/lootpanel:latest .
docker build -t ghcr.io/cptobvs/lootpanel-web:latest ../lootpanel-web
docker compose up -d
```

The API docs are at `/api/docs`. The login of the Twitch Drops bot only works locally if the backend runs as root, because its folder has to belong to root.

## Packages

In `src/main/kotlin`, by feature:

| Package | Content |
|---|---|
| `security`, `user`, `invite`, `accountrequest` | Login, users, invitation codes, requests for access or a new password |
| `instance` | The bots of the users: settings, start and stop, monitoring |
| `bot` | What differs between the kinds of bots |
| `docker` | Containers. On a server, the guard does this (`GuardServer`), locally the backend itself |
| `proxy` | Web pages of the bots |
| `console`, `results` | Console, channel points, savings goals, drops and claimed games. `IdleWatcher` finds bots that earn nothing |
| `twitch` | Who is live (`TwitchClient`, `LiveSchedule`). `DropsWatcher` reports drops and unlinked games of the Twitch Drops bot |
| `kick`, `steam` | Login, games and state of these bots |
| `store`, `epic`, `gog` | Claims at Epic and GOG without a browser (`StoreClaimer`), at Steam with `SteamStore` |
| `giveaway`, `cover` | List of all giveaways, images of games |
| `leaderboard` | Leaderboard, experience, daily chest, “Play together” (`SharedGamesService`) |
| `coin`, `shop`, `chat` | Coins (`CoinEarnings`), shop, chat |
| `game` | Casino: rules in `Roulette` and `Blackjack`, the shared rounds in the services |
| `mine` | Gold Rush: rules in `Mine`, shared shaft in `SharedShaft` |
| `event`, `notification` | Live updates for the web app (SSE), Web Push and Discord |
| `backup`, `update`, `check`, `system`, `storage`, `log`, `ipguard`, `settings` | Admin area |
| `config`, `common` | Configuration and shared helpers |
