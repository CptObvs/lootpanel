<p align="center">
  <img src="docs/media/banner.webp" alt="LootPanel: Münzen, Drops und Spiele fallen in eine Schatztruhe">
</p>

<p align="center">
  <b>Kanalpunkte, Drops und Spiele sammeln. Auf deinem eigenen Server, für dich und deine Freunde.</b>
</p>

<p align="center">
  <a href="#installation">Installation</a> ·
  <a href="docs/betrieb.md">Betrieb</a> ·
  <a href="docs/sicherheit.md">Sicherheit</a> ·
  <a href="docs/entwicklung.md">Entwicklung</a>
</p>

<table>
  <tr>
    <td align="center" width="25%"><img src="docs/media/coin.webp" height="72" alt=""><br><b>Kanalpunkte</b></td>
    <td align="center" width="25%"><img src="docs/media/parachute.webp" height="72" alt=""><br><b>Twitch Drops</b></td>
    <td align="center" width="25%"><img src="docs/media/kick-parachute.webp" height="72" alt=""><br><b>Kick Drops</b></td>
    <td align="center" width="25%"><img src="docs/media/handheld.webp" height="72" alt=""><br><b>Games Claimer</b></td>
  </tr>
  <tr>
    <td valign="top">Schaut deinen Streamern auf Twitch zu und nimmt Drops nebenbei mit.</td>
    <td valign="top">Sammelt nur Drops und sucht die Streams dafür selbst.</td>
    <td valign="top">Dasselbe für Kick, auf Wunsch nur für deine Spiele.</td>
    <td valign="top">Holt Spiele ab, die gerade nichts kosten: Epic, Prime Gaming, GOG, Steam und fünf weitere Stores.</td>
  </tr>
  <tr>
    <td align="center"><sub><a href="https://github.com/mpforce1/Twitch-Channel-Points-Miner">Twitch-Channel-Points-Miner</a></sub></td>
    <td align="center"><sub><a href="https://github.com/rangermix/TwitchDropsMiner">TwitchDropsMiner</a></sub></td>
    <td align="center"><sub><a href="https://github.com/jamezrin/lurkloot">Lurkloot</a></sub></td>
    <td align="center"><sub><a href="https://github.com/P-Adamiec/Free-Games-Claimer-Remaster">Free-Games-Claimer-Remaster</a></sub></td>
  </tr>
</table>

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/media/points-dark.webp">
  <img src="docs/media/points-light.webp" alt="Detailseite eines Bots mit Kanalpunkten, Streamern und Einstellungen">
</picture>

- **Alles im Browser:** Bots starten und einstellen, mit Live-Konsole und Statistik
- **Für mehrere Leute:** Nutzer kommen per Einladungscode dazu oder fragen einen Zugang an, jeder hat seine eigenen Bots
- **Repariert sich:** abgestürzte und hängende Bots starten von selbst neu
- **Meldet sich:** auf dem Handy, am PC oder bei Discord, wenn es neue Spiele gibt, ein Bot ausfällt oder ein Login fehlt
- **Pflegt sich fast selbst:** tägliche Backups, Prüfungen und Hinweise auf Updates

## Installation

Nötig sind ein Linux-Server mit [Docker](https://docs.docker.com/engine/install/), etwa 2 GB RAM und 12 GB freier Speicher.

```bash
sudo mkdir -p /opt/lootpanel && cd /opt/lootpanel
sudo curl -fsSLO https://raw.githubusercontent.com/CptObvs/lootpanel/main/compose.yaml

# Einstellungen: SITE_ADDRESS ist deine Domain oder ein Port wie :80, dazu eine zweite Adresse
# für die Oberflächen der Bots. Mit Domain: miner.example.com, miner.example.com:8443
sudo tee .env > /dev/null <<EOF
SITE_ADDRESS=:80, :8443
BOT_UI_PORT=8443
DATA_DIR=/opt/lootpanel/data
DB_PASSWORD=$(openssl rand -hex 24)
EOF
sudo chmod 600 .env

sudo docker compose up -d

# Passwort für den Nutzer admin, nach etwa einer halben Minute
sudo cat data/initial-password.txt
```

| Du hast … | Dann |
|---|---|
| eine Domain, die auf den Server zeigt | gibt es HTTPS automatisch. Die Ports 80 und 443 müssen erreichbar sein. |
| keine Domain | läuft die Seite unverschlüsselt. Das passt nur fürs Heimnetz. |
| schon einen Webserver | siehe [Eigener Webserver](docs/installation.md#eigener-webserver) |
| Programme, die sich an Dockers Netzwerkkarten stören | siehe [Eigenes Netz für Docker](docs/installation.md#eigenes-netz-für-docker) |
| die alte Python-Version | siehe [Umstieg](docs/installation.md#umstieg-von-der-python-version) |

Weitere Nutzer lädst du links unten über „Einladen“ ein, auf dem Handy unter „Einstellungen“.

> [!IMPORTANT]
> **Nur Leute einladen, denen du vertraust.** Der Browser eines Bots erreicht alles, was der Server erreicht, zum Beispiel Geräte im Heimnetz. [Mehr zur Sicherheit](docs/sicherheit.md)

## Im Alltag

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/media/games-dark.webp">
  <img src="docs/media/games-light.webp" alt="Games Claimer mit den abgeholten Spielen">
</picture>

| Aufgabe | In `/opt/lootpanel` |
|---|---|
| [Aktualisieren](docs/betrieb.md#updates) | `sudo docker compose pull && sudo docker compose up -d` |
| `.env` geändert ([alle Optionen](.env.example)) | `sudo docker compose up -d` |
| Logs ansehen | `sudo docker compose logs -f api` |

Mehr dazu: [Games Claimer einrichten](docs/betrieb.md#games-claimer) · [Updates](docs/betrieb.md#updates) · [Backups und Umzug](docs/betrieb.md#backups-und-umzug) · [Passwort vergessen](docs/betrieb.md#passwort-vergessen) · [Punkte-Miner austauschen](docs/betrieb.md#punkte-miner-austauschen)

## Mitentwickeln

| Repo | Inhalt |
|---|---|
| **lootpanel** (hier) | Backend mit Kotlin und Spring Boot, dazu die Installation: [Entwicklung](docs/entwicklung.md) |
| **[lootpanel-web](https://github.com/CptObvs/lootpanel-web)** | Weboberfläche mit Angular |
