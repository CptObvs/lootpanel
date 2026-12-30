[← LootPanel](../README.de.md)

# Entwicklung am Backend

Kotlin, Spring Boot und PostgreSQL, nötig ist JDK 25. Regeln für Beiträge stehen in [AGENTS.md](../AGENTS.md), was warum drin ist oder nicht in [entscheidungen.md](entscheidungen.md), die Weboberfläche liegt in [lootpanel-web](https://github.com/CptObvs/lootpanel-web).

```bash
./gradlew bootRun --args='--spring.profiles.active=local'   # http://127.0.0.1:8000/api
```

Das Profil `local` braucht weder PostgreSQL noch eine `.env`: Die Datenbank (H2) liegt im Arbeitsspeicher, der Login ist `admin` / `admin`. Beim Beenden ist alles weg. Bots starten nur, wenn Docker läuft, Backups gehen damit nicht. Auf dem Server lässt sich das Profil nicht einschalten, weil H2 im fertigen Programm fehlt.

Mit PostgreSQL, wie auf dem Server (für Backups auch `pg_dump` und `psql` ab Version 18):

```bash
docker run -d --name lootpanel-db -p 127.0.0.1:5433:5432 \
  -e POSTGRES_DB=lootpanel -e POSTGRES_USER=lootpanel -e POSTGRES_PASSWORD=lootpanel postgres:18-alpine
./gradlew bootRun      # Daten in ./data
./gradlew check        # Tests (starten selbst eine Datenbank, brauchen Docker) und Codestil
./gradlew ktlintFormat # Codestil korrigieren
```

Wie auf dem Server, mit Wächter und eigenem Stand:

```bash
docker build -t ghcr.io/cptobvs/lootpanel:latest .
docker build -t ghcr.io/cptobvs/lootpanel-web:latest ../lootpanel-web
docker compose up -d      # braucht eine .env, siehe README
```

Bots laufen als der Besitzer des Datenordners, auf dem Server also als Nutzer 10001. Nur der Twitch-Drops-Miner ist in seinem Container root. Sein Login geht lokal nur, wenn auch das Backend als root läuft, weil sein Datenordner root gehören muss.

Mit dem Profil `local` haben die Oberflächen der Bots die Adresse `http://localhost:8000`, die Weboberfläche läuft auf `http://localhost:4200`.

Die API-Doku liegt unter `/api/docs`, abschaltbar mit `ENABLE_SWAGGER=false`. Eine `.env` ist nicht nötig, wird aber gelesen, wenn sie da ist.

## Aufbau

Der Code unter `src/main/kotlin` ist nach Funktionen aufgeteilt. Innerhalb eines Pakets geht es vom Controller über Service und ServiceImpl zum Repository.

| Paket | Inhalt |
|---|---|
| `security` | Login, Registrierung, Tokens, Zugriffsregeln |
| `user`, `invite` | Nutzerverwaltung und Einladungscodes |
| `accountrequest` | Anfragen ohne Login: Zugang ohne Code, vergessenes Passwort |
| `instance` | Bots der Nutzer: Einstellungen, Start und Stopp, Überwachung |
| `bot` | Was sich zwischen den Bot-Arten unterscheidet |
| `console`, `results` | Konsole, Kanalpunkte, Sparziele (`PointsGoals`), Drops und abgeholte Spiele. `IdleWatcher` findet Bots, die nichts bekommen |
| `leaderboard` | Rangliste, Erfahrungspunkte (`Experience`), Besuche und die tägliche Truhe (`ChestService`) |
| `chat` | Chat aller Nutzer |
| `game` | Schloss des Tages: Regeln in `Lock`. Casino: Regeln in `Roulette` und `Blackjack`, die gemeinsame Runde in `RouletteTable`. Säuremine: Regeln in `AcidMine` |
| `mine` | „Tiefenrausch“: Regeln in `Mine`, der gemeinsame Schacht in `SharedShaft` |
| `coin` | Coins: Kontostand, Verlauf und wofür es welche gibt (`CoinEarnings`) |
| `shop` | Keys und andere Belohnungen für Coins, Vorteile, Zeichen und Farben für den Namen |
| `store` | Holt für die Games Claimer bei Epic und GOG ohne Browser ab (`StoreClaimer`). Welche Stores den Browser brauchen, sagt `BrowserStores`. Jeder Store setzt `OwnStore` um |
| `epic`, `gog` | Die Schnittstellen der beiden Stores |
| `twitch` | Fragt Twitch ohne Login (`TwitchClient`). `LiveSchedule` startet und stoppt danach Punkte-Bots |
| `giveaway` | Gratisspiele aller Stores, Liste von GamerPower |
| `kick` | Login, Spiele und Drops des Kick-Miners, startet ihn nur bei Drops |
| `steam` | Login, Pause, Spiele, Karten und Gratisspiele des Steam-Bots |
| `docker` | Steuerung der Container. Auf dem Server übernimmt das der Wächter (`GuardServer`), lokal das Backend selbst |
| `proxy` | Weiterleitung zu den Oberflächen der Bots |
| `event` | Live-Updates für die Weboberfläche (SSE) |
| `notification` | Nachrichten auf Geräte (Web Push) und bei Discord |
| `ipguard` | Besucher-IPs und Sperren |
| `cover` | Bilder der Spiele |
| `backup` | Kopien der Datenbank |
| `update` | Suche nach Updates, Neustart veralteter Bots |
| `check`, `system`, `storage`, `log` | Zustand des Servers, Speicherplatz und Log |
| `settings` | Regeln für alle |
| `config`, `common` | Einstellungen und gemeinsame Bausteine |

Was das Programm tun soll, steht in [`openspec/specs`](../openspec/specs), auch für die Weboberfläche. Größere Änderungen beginnen dort mit einem Vorschlag, siehe [AGENTS.md](../AGENTS.md#openspec).

Migrationen für die Datenbank liegen in `src/main/resources/db/migration` und laufen beim Start automatisch.
