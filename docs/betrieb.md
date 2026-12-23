[← LootPanel](../README.md)

# Betrieb

Alle Befehle laufen in `/opt/lootpanel`.

- [Games Claimer](#games-claimer)
- [Admin-Bereich](#admin-bereich)
- [Updates](#updates)
- [Backups und Umzug](#backups-und-umzug)
- [Passwort vergessen](#passwort-vergessen)
- [Punkte-Miner austauschen](#punkte-miner-austauschen)

## Games Claimer

Ein Bot holt für alle ausgewählten Stores ab. „Einloggen“ anklicken: LootPanel öffnet für jeden Store dessen Login-Seite im Browser des Bots, auch wenn es dort gerade nichts gratis gibt. Nach dem letzten Store startet der Bot von selbst.

- **Jeder Store hat ein eigenes Browserprofil.** Ein Login im Fenster eines anderen Stores geht verloren.
- **Solange ein Login offen ist, holt der Bot nichts ab.** Bleibt er liegen, macht der Bot nach der Wartezeit aus den Einstellungen (30 Minuten) weiter.
- **Läuft ein Login später ab,** meldet sich der Bot, und die Seite zeigt den Store wieder an.

Zugangsdaten für die Stores speichert LootPanel nicht, nur die Browser-Sitzung im Datenordner des Bots.

Jeder stellt seinen Bot selbst ein:

- **Stores:** Am Anfang sind Epic Games, Prime Gaming, GOG und Steam gewählt.
- **Zeitplan:** alle paar Stunden oder jeden Tag zu einer festen Uhrzeit. Admins legen den kürzesten Abstand unter „Regeln“ fest.
- **Pro Store:** DLCs bei Steam, Epic und Microsoft, Handyspiele für Android und iOS bei Epic. Steam lässt sich auf die Aktionen beschränken, die GamerPower listet. DLCs, zu denen das Hauptspiel fehlt, überspringt der Bot bei Steam und Epic. Ist das Hauptspiel bei Steam kostenlos, holt er es mit.
- **Login:** wie lange der Bot wartet und ob er sich dafür auf Discord meldet.

Änderungen gelten ab dem nächsten Start des Bots. Bei Steam holt er nur Bezahlspiele, die gerade zu 100 % reduziert sind. Codes, zum Beispiel von Prime Gaming, stehen in der Liste und lassen sich als eingelöst abhaken.

Captchas lassen sich im selben Browserfenster lösen. `DOCKER_TIMEZONE` muss zur Zeitzone des Internetanschlusses passen. Automatisiertes Abholen kann gegen die Nutzungsbedingungen der Stores verstoßen, das Risiko trägt der Account.

## Admin-Bereich

- **Alles prüfen** testet auf einen Klick Docker, Datenbank, Speicherplatz, Arbeitsspeicher, Internet, Backups, Passwort, Bots und Updates. Das läuft auch jede Nacht.
- **Regeln** gelten für alle: Bots pro Nutzer, Arbeitsspeicher pro Bot, Such-Intervall, Anzahl der Backups. Sie stehen in der Datenbank, nicht mehr in der `.env`.
- **Server** zeigt Backups, Speicherplatz, Besucher und das Log. Dort steht auch, welcher Admin was geändert hat.

## Updates

Jede Nacht um 5 Uhr (`UPDATE_CHECK_CRON`) prüft das Backend zwei Dinge:

- **Bots:** Neuere Docker-Images werden heruntergeladen und nicht mehr benötigte Versionen gelöscht. Laufende Bots wechseln erst beim Neustart auf die neue Version, einzeln oder alle zusammen per Klick. Auf Wunsch geschieht das direkt nach der nächtlichen Prüfung (Regel „Bots selbst aktualisieren“).
- **LootPanel selbst:** Unter „Updates“ stehen neue Commits auf GitHub. „Update installieren“ sichert die Datenbank und startet `install.sh` auf dem Server.

Von Hand geht es im Ordner der Installation so. `update.sh` lädt auch die Bots neu und richtet den Knopf ein:

```bash
cd /opt/lootpanel
sudo ./update.sh
```

Oder nur mit Docker Compose:

```bash
cd /opt/lootpanel
sudo git pull --ff-only
sudo docker compose build api
sudo docker compose up -d --build --wait
```

Den Knopf gibt es nur nach einer Installation [mit Script](installation.md#mit-script). `install.sh` richtet dafür `lootpanel-update.path` ein: Es wartet auf eine Datei in `data/update`, die das Backend anlegt. Wer das nicht möchte, schaltet es mit `sudo systemctl disable --now lootpanel-update.path` ab. Das nächste `install.sh` schaltet es wieder ein.

Mit `DOCKER_PULL_ON_START=false` bleiben auch bei der Prüfung alle Bot-Images, wie sie sind.

## Backups und Umzug

Jede Nacht landet eine Kopie der Datenbank in `data/backups`. Im Admin-Bereich unter „Server“ lassen sich Kopien auch sofort erstellen, herunterladen und zurückspielen. Sie enthalten Zugangsdaten wie Webhooks und Passwort-Hashes. Die Ordner der Bots mit ihren Logins (`data/instances`) gehören nicht dazu.

**Auf einen neuen Server umziehen:** dort installieren, `data/instances` und eine Datei aus `data/backups` in dieselben Ordner kopieren und das Backup im Admin-Bereich zurückspielen.

**Alles selbst sichern:** den Ordner `data` und die Datei `.env` an einen anderen Ort kopieren.

## Passwort vergessen

Ein Admin kann das Passwort anderer Nutzer in der Oberfläche zurücksetzen. Kommt auch der Admin nicht mehr hinein:

1. In `.env` die Zeile `RESET_PASSWORD_FOR=admin` ergänzen (oder einen anderen Nutzernamen).
2. `sudo docker compose up -d --wait` ausführen und das neue Passwort lesen: `sudo cat data/initial-password.txt`
3. Die Zeile wieder löschen und `sudo docker compose up -d` ausführen. Sonst gibt es bei jedem Start ein neues Passwort.

In derselben Datei steht nach der Installation das erste Passwort. Sie verschwindet, sobald es geändert wird.

## Punkte-Miner austauschen

LootPanel nutzt den Fork von mpforce1, weil das [Original](https://github.com/rdavydov/Twitch-Channel-Points-Miner-v2) seit Juli 2026 nicht mehr aktualisiert wurde und keine Drops mehr findet. Andere Forks mit derselben `run.py` gehen auch:

1. In `.env` die Zeile `POINTS_DOCKER_IMAGE` ändern, zum Beispiel auf `rdavidoff/twitch-channel-points-miner-v2:latest` (Original) oder `ghcr.io/armi1014/twitch-channel-points-miner-v2:latest`.
2. `sudo docker compose up -d` ausführen und die Bots neu starten.

## Kick Drops

Der Login geht nur mit der Kick-App auf dem Handy: Bot starten, „Code anzeigen“ anklicken, den QR-Code scannen und den Code bestätigen. Er gilt fünf Minuten. Manche Drops gibt es nur mit einem verknüpften Spielkonto, das musst du einmalig selbst verknüpfen.

Das Image ist in `.env` mit `KICK_DOCKER_IMAGE` auf eine Version festgelegt, die zu LootPanel passt. Neue Versionen kommen mit den Updates von LootPanel.
