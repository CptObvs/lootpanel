<p align="center">
  <img src="docs/media/banner.webp" alt="LootPanel: coins, drops and games fall into a treasure chest">
</p>

<p align="center">
  <b>Bots that claim channel points, drops, Steam cards and store giveaways for you. On your own server, for you and your friends.</b>
</p>

<p align="center">
  <a href="#install">Install</a> ·
  <a href="docs/betrieb.md">Operation</a> ·
  <a href="docs/sicherheit.md">Security</a> ·
  <a href="docs/entwicklung.md">Development</a> ·
  <a href="https://github.com/CptObvs/lootpanel/releases">Releases</a> ·
  <a href="README.de.md">Deutsch</a>
</p>

<table>
  <tr>
    <td align="center" width="20%"><img src="docs/media/coin.webp" height="72" alt=""><br><b>Twitch points + drops</b></td>
    <td align="center" width="20%"><img src="docs/media/parachute.webp" height="72" alt=""><br><b>Twitch drops only</b></td>
    <td align="center" width="20%"><img src="docs/media/kick-parachute.webp" height="72" alt=""><br><b>Kick drops</b></td>
    <td align="center" width="20%"><img src="docs/media/handheld.webp" height="72" alt=""><br><b>Games Claimer</b></td>
    <td align="center" width="20%"><img src="docs/media/cards.webp" height="72" alt=""><br><b>Steam cards</b></td>
  </tr>
  <tr>
    <td valign="top">Watches your streamers and claims their drops along the way. One bot does both.</td>
    <td valign="top">For drops of certain games. Finds the streams by itself.</td>
    <td valign="top">The same for Kick. Only runs while there are drops.</td>
    <td valign="top">Claims what Epic, Prime Gaming, GOG and Steam give away.</td>
    <td valign="top">Collects the trading cards of your Steam games. You choose which.</td>
  </tr>
  <tr>
    <td align="center"><sub><a href="https://github.com/mpforce1/Twitch-Channel-Points-Miner">Twitch-Channel-Points-Miner</a></sub></td>
    <td align="center"><sub><a href="https://github.com/rangermix/TwitchDropsMiner">TwitchDropsMiner</a></sub></td>
    <td align="center"><sub><a href="https://github.com/jamezrin/lurkloot">Lurkloot</a></sub></td>
    <td align="center"><sub><a href="https://github.com/P-Adamiec/Free-Games-Claimer-Remaster">Free-Games-Claimer-Remaster</a></sub></td>
    <td align="center"><sub><a href="https://github.com/JustArchiNET/ArchiSteamFarm">ArchiSteamFarm</a></sub></td>
  </tr>
</table>

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/media/bots-dark.webp">
  <img src="docs/media/bots-light.webp" alt="Overview of the bots with points, drops and their state">
</picture>

- **All in the browser:** start and set up bots, live console, statistics, in English and German
- **For several people:** everyone has their own bots, new users need an invitation or your approval
- **Epic and GOG without a browser in the background:** Log in once in your own, then the bot claims there directly
- **Savings goals:** pick a reward of your streamer and learn when you have enough channel points
- **Coins:** Running bots earn them, thrifty ones twice as many. Spend them on keys and perks in the shop, or play roulette together
- **Repairs itself:** bots that crash or hang start again. If one runs but earns nothing, LootPanel tells you
- **Free games at a glance:** what all stores give away right now, even without a bot ([source](https://www.gamerpower.com))
- **Tells you:** on the phone, the PC or Discord, when there is new loot, a bot fails or a login is missing
- **Low maintenance:** nightly backups, checks and a hint when there are updates

<table>
  <tr>
    <td width="50%" valign="top"><img src="docs/media/points.webp" alt=""><br><b>Every bot in detail</b><br>Points per day, streamers and settings</td>
    <td width="50%" valign="top"><img src="docs/media/games.webp" alt=""><br><b>Your loot</b><br>What was claimed, from which store, and codes to redeem</td>
  </tr>
  <tr>
    <td valign="top"><img src="docs/media/community.webp" alt=""><br><b>Community</b><br>Levels, badges, leaderboard, daily chest, a small game, casino, shop and chat</td>
    <td valign="top" align="center"><img src="docs/media/phone.webp" width="240" alt=""><br><b>On the phone, too</b><br>Light and dark</td>
  </tr>
</table>

## Install

You need a Linux server with [Docker](https://docs.docker.com/engine/install/), about 2 GB of memory and 12 GB of free storage.

```bash
sudo mkdir -p /opt/lootpanel && cd /opt/lootpanel
sudo curl -fsSLO https://raw.githubusercontent.com/CptObvs/lootpanel/main/compose.yaml

# SITE_ADDRESS is your domain or a port like :80, plus a second address for the web UIs of the bots.
# With a domain: panel.example.com, panel.example.com:8443
sudo tee .env > /dev/null <<EOF
SITE_ADDRESS=:80, :8443
BOT_UI_PORT=8443
DATA_DIR=/opt/lootpanel/data
DB_PASSWORD=$(openssl rand -hex 24)
EOF
sudo chmod 600 .env

sudo docker compose up -d

# Password of the user admin, after about half a minute
sudo cat data/initial-password.txt
```

| You have … | Then |
|---|---|
| a domain that points to the server | HTTPS works by itself. Ports 80, 443 and 8443 must be reachable. |
| no domain | the page is not encrypted. That is only fine at home. |
| a web server already | see [own web server](docs/installation.md#eigener-webserver) (German, the settings are copy and paste) |
| programs that are disturbed by the network cards of Docker | see [separate network for Docker](docs/installation.md#eigenes-netz-für-docker) (German) |

**First steps:** log in, click “New bot”, choose what to collect. The page of the bot shows what is still missing, usually a login.

> [!IMPORTANT]
> **Only invite people you trust.** The browser of a bot reaches everything the server reaches, for example devices at home. Collecting automatically can break the terms of Twitch, Kick and the stores, and Steam forbids it explicitly. The accounts bear that risk.

## Everyday use

| Task | In `/opt/lootpanel` |
|---|---|
| Update | `sudo docker compose pull && sudo docker compose up -d` |
| Changed `.env` ([all options](.env.example)) | `sudo docker compose up -d` |
| Read the logs | `sudo docker compose logs -f api` |

The guides are in German: [games claimer](docs/betrieb.md#games-claimer) · [Kick](docs/betrieb.md#kick-drops) · [Steam cards](docs/betrieb.md#steam-karten) · [updates](docs/betrieb.md#updates) · [backups and moving](docs/betrieb.md#backups-und-umzug) · [forgotten password](docs/betrieb.md#passwort-vergessen)

## Contribute

| Where | What |
|---|---|
| **lootpanel** (here) | Backend in Kotlin with Spring Boot, and the installation: [development](docs/entwicklung.md) |
| **[lootpanel-web](https://github.com/CptObvs/lootpanel-web)** | Web app in Angular |
| **[openspec](openspec/specs)** | What LootPanel does, in short [specs](https://github.com/Fission-AI/OpenSpec) for both |
