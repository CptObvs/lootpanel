<p align="center">
  <img src="docs/media/banner.webp" alt="LootPanel: Münzen, Drops und Spiele fallen in eine Schatztruhe">
</p>

<p align="center">
  <b>Bots, die Kanalpunkte, Drops, Steam-Karten und verschenkte Spiele für dich abholen. Auf deinem eigenen Server, für dich und deine Freunde.</b>
</p>

<p align="center">
  <a href="#installation">Installation</a> ·
  <a href="docs/betrieb.md">Betrieb</a> ·
  <a href="docs/sicherheit.md">Sicherheit</a> ·
  <a href="docs/entwicklung.md">Entwicklung</a> ·
  <a href="https://github.com/CptObvs/lootpanel/releases">Versionen</a> ·
  <a href="README.md">English</a>
</p>

<table>
  <tr>
    <td align="center" width="20%"><img src="docs/media/coin.webp" height="72" alt=""><br><b>Twitch Punkte + Drops</b></td>
    <td align="center" width="20%"><img src="docs/media/parachute.webp" height="72" alt=""><br><b>Twitch nur Drops</b></td>
    <td align="center" width="20%"><img src="docs/media/kick-parachute.webp" height="72" alt=""><br><b>Kick Drops</b></td>
    <td align="center" width="20%"><img src="docs/media/handheld.webp" height="72" alt=""><br><b>Games Claimer</b></td>
    <td align="center" width="20%"><img src="docs/media/cards.webp" height="72" alt=""><br><b>Steam Karten</b></td>
  </tr>
  <tr>
    <td valign="top">Schaut deinen Streamern zu und holt ihre Drops gleich mit ab. Ein Bot macht beides.</td>
    <td valign="top">Für Drops bestimmter Spiele. Sucht die Streams selbst.</td>
    <td valign="top">Dasselbe für Kick. Läuft nur, solange es Drops gibt.</td>
    <td valign="top">Holt ab, was Epic, Prime Gaming, GOG und Steam verschenken.</td>
    <td valign="top">Sammelt die Karten deiner Steam-Spiele. Welche, suchst du aus.</td>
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
  <img src="docs/media/bots-light.webp" alt="Übersicht der Bots mit Punkten, Drops und Status">
</picture>

- **Alles im Browser:** Bots starten und einstellen, Live-Konsole, Statistik, auf Deutsch und Englisch
- **Für mehrere Leute:** Jeder hat eigene Bots, neue Nutzer brauchen eine Einladung oder deine Freigabe
- **Epic und GOG ohne Browser im Hintergrund:** Einmal im eigenen Browser einloggen, danach holt der Bot dort alles direkt ab
- **Sparziele:** Such dir eine Belohnung bei deinem Streamer aus und erfahre, wann deine Kanalpunkte reichen
- **Coins:** Laufende Bots verdienen sie, sparsame doppelt. Ausgeben im Shop für Keys und Vorteile oder gemeinsam beim Roulette
- **Repariert sich:** Abgestürzte und hängende Bots starten von selbst neu. Läuft einer, bekommt aber nichts, sagt LootPanel Bescheid
- **Gratisspiele auf einen Blick:** was alle Stores gerade verschenken, auch ohne Bot ([Quelle](https://www.gamerpower.com))
- **Meldet sich:** auf dem Handy, am PC oder bei Discord, wenn es neue Beute gibt, ein Bot ausfällt oder ein Login fehlt
- **Pflegt sich fast selbst:** nächtliche Backups, Prüfungen und Hinweise auf Updates

<table>
  <tr>
    <td width="50%" valign="top"><img src="docs/media/points.webp" alt=""><br><b>Jeder Bot im Detail</b><br>Punkte pro Tag, Streamer und Einstellungen</td>
    <td width="50%" valign="top"><img src="docs/media/games.webp" alt=""><br><b>Deine Beute</b><br>Was abgeholt wurde, aus welchem Store, und Codes zum Einlösen</td>
  </tr>
  <tr>
    <td valign="top"><img src="docs/media/community.webp" alt=""><br><b>Community</b><br>Level, Abzeichen, Rangliste, tägliche Truhe, Minispiel, Casino, Shop und Chat</td>
    <td valign="top" align="center"><img src="docs/media/phone.webp" width="240" alt=""><br><b>Auch auf dem Handy</b><br>Hell und dunkel</td>
  </tr>
</table>

## Installation

Nötig sind ein Linux-Server mit [Docker](https://docs.docker.com/engine/install/), etwa 2 GB RAM und 12 GB freier Speicher.

```bash
sudo mkdir -p /opt/lootpanel && cd /opt/lootpanel
sudo curl -fsSLO https://raw.githubusercontent.com/CptObvs/lootpanel/main/compose.yaml

# SITE_ADDRESS ist deine Domain oder ein Port wie :80, dazu eine zweite Adresse für die Oberflächen der Bots.
# Mit Domain: panel.example.com, panel.example.com:8443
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
| eine Domain, die auf den Server zeigt | gibt es HTTPS automatisch. Die Ports 80, 443 und 8443 müssen erreichbar sein. |
| keine Domain | läuft die Seite unverschlüsselt. Das passt nur fürs Heimnetz. |
| schon einen Webserver | siehe [Eigener Webserver](docs/installation.md#eigener-webserver) |
| Programme, die sich an Dockers Netzwerkkarten stören | siehe [Eigenes Netz für Docker](docs/installation.md#eigenes-netz-für-docker) |

**Erste Schritte:** einloggen, „Neuer Bot“ anklicken, aussuchen, was er sammeln soll. Was dann noch fehlt, meist ein Login, zeigt die Seite des Bots.

> [!IMPORTANT]
> **Nur Leute einladen, denen du vertraust.** Der Browser eines Bots erreicht alles, was der Server erreicht, zum Beispiel Geräte im Heimnetz. Automatisches Sammeln kann gegen die Regeln von Twitch, Kick und den Stores verstoßen, Steam verbietet es ausdrücklich. Das Risiko tragen die Accounts.

## Im Alltag

| Aufgabe | In `/opt/lootpanel` |
|---|---|
| Aktualisieren | `sudo docker compose pull && sudo docker compose up -d` |
| `.env` geändert ([alle Optionen](.env.example)) | `sudo docker compose up -d` |
| Logs ansehen | `sudo docker compose logs -f api` |

Anleitungen: [Games Claimer](docs/betrieb.md#games-claimer) · [Kick](docs/betrieb.md#kick-drops) · [Steam](docs/betrieb.md#steam-karten) · [Updates](docs/betrieb.md#updates) · [Backups und Umzug](docs/betrieb.md#backups-und-umzug) · [Passwort vergessen](docs/betrieb.md#passwort-vergessen)

## Mitmachen

| Wo | Was |
|---|---|
| **lootpanel** (hier) | Backend in Kotlin mit Spring Boot, dazu die Installation: [Entwicklung](docs/entwicklung.md) |
| **[lootpanel-web](https://github.com/CptObvs/lootpanel-web)** | Weboberfläche in Angular |
| **[openspec](openspec/specs)** | Was LootPanel tut, in kurzen [Specs](https://github.com/Fission-AI/OpenSpec) für beide, auf Englisch |
