<p align="center">
  <img src="docs/media/banner.webp" alt="LootPanel: coins, drops and games fall into a treasure chest">
</p>

<p align="center">
  <b>Bots that claim channel points, drops, Steam cards and store giveaways for you. On your own server, for you and your friends.</b>
</p>

<p align="center">
  <a href="#install">Install</a> ·
  <a href="docs/operation.md">Operation</a> ·
  <a href="docs/security.md">Security</a> ·
  <a href="docs/development.md">Development</a> ·
  <a href="https://github.com/CptObvs/lootpanel/releases">Releases</a>
</p>

<table>
  <tr>
    <td align="center" width="20%"><img src="docs/media/coin.webp" height="72" alt=""><br><b>Twitch Points + Drops</b></td>
    <td align="center" width="20%"><img src="docs/media/parachute.webp" height="72" alt=""><br><b>Twitch Drops</b></td>
    <td align="center" width="20%"><img src="docs/media/kick-parachute.webp" height="72" alt=""><br><b>Kick Drops</b></td>
    <td align="center" width="20%"><img src="docs/media/handheld.webp" height="72" alt=""><br><b>Games Claimer</b></td>
    <td align="center" width="20%"><img src="docs/media/cards.webp" height="72" alt=""><br><b>Steam cards</b></td>
  </tr>
  <tr>
    <td valign="top">Watches your streamers and claims their drops along the way. One bot does both.</td>
    <td valign="top">For drops of the games you pick. Finds the streams by itself.</td>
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

- **All in the browser:** set up bots, see what they collect, on the PC and the phone, in English and German
- **For you and your friends:** everyone has their own bots, new users need an invitation or your approval
- **Little work:** failed bots start again, backups run every night, and you get a message when a login is missing
- **Something to do meanwhile:** levels, a shared casino and Gold Rush, a small game that also runs offline

<table>
  <tr>
    <td width="50%" valign="top"><img src="docs/media/points.webp" alt=""><br><b>Every bot in detail</b><br>Points per day, streamers, savings goals and settings</td>
    <td width="50%" valign="top"><img src="docs/media/games.webp" alt=""><br><b>Your loot</b><br>Claimed games and the codes you still have to redeem</td>
  </tr>
  <tr>
    <td valign="top"><img src="docs/media/community.webp" alt=""><br><b>Community</b><br>Leaderboard, daily chest, casino, shop and chat</td>
    <td valign="top" align="center"><img src="docs/media/phone.webp" width="240" alt=""><br><b>On the phone, too</b><br>As an app on the home screen, light and dark</td>
  </tr>
</table>

## Install

> [!IMPORTANT]
> **Only invite people you trust.** The browser of a bot reaches everything the server reaches, for example devices at home. Collecting automatically can break the terms of Twitch, Kick and the stores, and Steam forbids it explicitly. The accounts bear that risk.

You need a Linux server with [Docker](https://docs.docker.com/engine/install/), about 2 GB of memory and 12 GB of free storage.

**1. Download and configure.** You can paste this as it is:

```bash
sudo mkdir -p /opt/lootpanel && cd /opt/lootpanel
sudo curl -fsSLO https://raw.githubusercontent.com/CptObvs/lootpanel/main/compose.yaml
sudo tee .env > /dev/null <<EOF
SITE_ADDRESS=:80, :8443
BOT_UI_PORT=8443
DATA_DIR=/opt/lootpanel/data
DB_PASSWORD=$(openssl rand -hex 24)
EOF
sudo chmod 600 .env
```

**2. Choose the address.** Port 8443 is for the web pages of the bots.

| You have … | Do this |
|---|---|
| a domain that points to the server | Set `SITE_ADDRESS=panel.example.com, panel.example.com:8443` in `.env`. HTTPS works by itself if ports 80, 443 and 8443 are reachable. |
| no domain | Nothing. The page is not encrypted, so only use it at home. Notifications on your devices and starting the app offline need HTTPS. |
| a web server that already uses ports 80 and 443 | See [own web server](docs/installation.md#own-web-server). |

**3. Start** and read the password of the user `admin` after about half a minute:

```bash
sudo docker compose up -d
sudo cat data/initial-password.txt
```

Now log in, click “New bot” and choose what to collect. The page of the bot shows what is still missing, usually a login.

## Everyday use

| Task | In `/opt/lootpanel` |
|---|---|
| Update | `sudo docker compose pull && sudo docker compose up -d` |
| Apply a changed `.env` ([all options](.env.example)) | `sudo docker compose up -d` |
| Read the log | `sudo docker compose logs -f api` |

More: [updates](docs/operation.md#updates) · [backups and moving](docs/operation.md#backups) · [forgotten password](docs/operation.md#forgotten-password) · [notes on each bot](docs/operation.md#bots)

## Contribute

The backend (Kotlin, Spring Boot) and the installation are here, see [development](docs/development.md). The web app (Angular) is in [lootpanel-web](https://github.com/CptObvs/lootpanel-web). What LootPanel does is described in short [specs](openspec/specs) for both.
