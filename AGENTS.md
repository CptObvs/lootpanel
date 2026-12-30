# LootPanel – Backend

Für Menschen und Agents, die hier weiterarbeiten. Was das Programm kann und wie es installiert wird, steht in der [README](README.de.md).

Das Projekt besteht aus zwei Repos, die nur in derselben Version zusammenpassen: diesem Backend und der Weboberfläche [lootpanel-web](https://github.com/CptObvs/lootpanel-web).

## Befehle

```bash
./gradlew check                    # Tests und Codestil, braucht JDK 25 und laufendes Docker
./gradlew test --tests '*InstanceTest'
./gradlew ktlintFormat             # Codestil korrigieren
./gradlew bootRun --args=--spring.profiles.active=local   # http://127.0.0.1:8000/api, Login admin/admin, ohne Datenbank
```

Vor jedem Commit muss `./gradlew check` durchlaufen. Warnungen des Compilers sind Fehler.

Commits auf Englisch nach [Conventional Commits](https://www.conventionalcommits.org), zum Beispiel `feat: add store filter`.

## Aufbau

- Pakete nach Funktion, darin Controller → Service (Interface) → ServiceImpl → Repository. Die Liste der Pakete steht in [docs/entwicklung.md](docs/entwicklung.md).
- Was warum eingebaut ist oder nicht, steht in [docs/entscheidungen.md](docs/entscheidungen.md). Vor neuen Ideen lesen, neue Entscheidungen eintragen.
- `docs/media` enthält die Bilder der README. Gezeigt werden nur erfundene Streamer und Spiele.
- Anfragen und Antworten sind eigene Datenklassen, keine Entities. Ausnahme: `PointsSettings`, `ClaimSettings`, `SteamSettings` und `SettingsDto` sind beides.
- Die API spricht snake_case. Enums mit API-Namen implementieren `NamedValue`.
- Was sich zur Laufzeit ändern lässt, gehört in `settings` (Admin → Regeln). In die `.env` gehört nur, was vor dem Start feststehen muss.
- Nach Änderungen an einem Bot `InstanceChanged` veröffentlichen, sonst aktualisiert sich die Oberfläche nicht. Beobachter eines laufenden Bots nehmen dafür `InstanceUpdates`, weil ihr Stand schon alt sein kann.
- Fehlertexte sind Englisch. Übersetzt werden sie in der Oberfläche unter `server` in `i18n/de.ts`.

## OpenSpec

`openspec/specs` beschreibt kurz und auf Englisch, was LootPanel tut, für beide Repos. Bei Änderungen, die Nutzer bemerken, dort mitziehen:

```bash
npm install -g @fission-ai/openspec
openspec new change add-something   # proposal, design, tasks und die geänderten Specs schreiben
openspec validate --all
openspec archive add-something      # nach dem Umsetzen, übernimmt die Specs
```

## Häufige Aufgaben

**Datenbank ändern:** eine neue Datei mit der nächsten Nummer in `src/main/resources/db/migration` anlegen. Vorhandene nie ändern: Flyway startet sonst bei niemandem mehr. SQL muss auch mit H2 laufen (`LocalProfileTest`).

**Einstellung für einen Bot:** Feld in `PointsSettings` oder `ClaimSettings`, Spalte per Migration, Verwendung in der `prepare`-Kette des Bots (`bot/`), danach das Formular in der Oberfläche.

**Neue Art Bot:** Konstante in `BotType` und eine Klasse in `bot/`, die `Bot` oder `BrowserBot` implementiert, dazu das Image in `AppProperties` und `application.yml`. In der Oberfläche kommt ein Eintrag in `miner-types.ts` und `i18n` dazu.

**Kick-Miner aktualisieren:** Das Image ist auf eine Version festgelegt, weil `KickClient` dessen API und `KickDropsWatcher` dessen Ausgabe liest. Lurkloot 2.0 ändert beides. Vor einer neuen Version Login, Spieleliste und abgeholte Drops prüfen.

**Steam-Bot aktualisieren:** Auch hier ist die Version fest, `SteamClient` nutzt die API von ArchiSteamFarm. Vor einer neuen Version Login, Pause, das Auslassen von Spielen und schnelles Stoppen prüfen. Letztes hängt an einem Eintrag in `ASF.json`, den `SteamBot` erklärt.

**Anderer Punkte-Miner:** `POINTS_DOCKER_IMAGE` ändern. `twitch-points.py` muss mit dem Original und seinen Forks laufen, also nur nutzen, was alle kennen. Es hängt sich an `claim_drop`, um Drops zu notieren. Nach einem Update prüfen, ob neue Drops noch in der Liste erscheinen.

**Neuer Store für den Games Claimer:** Konstante in `GameStore` mit dem Namen, den der Bot in `STORES` erwartet, dem aus seiner Ausgabe, der Login-Seite und dem Browserprofil. `StoreLogins` liest aus der Ausgabe, welcher Store auf den Login wartet. In der Oberfläche ein Eintrag in `stores.ts`.

**Startseite für Fremde:** Zwei HTML-Dateien in `public/landing` der Weboberfläche, ausgeliefert vom `Caddyfile`, wenn `PUBLIC_URL` gesetzt ist. Platzhalter stehen in `[[ ]]`. Änderungen in beiden Sprachen nachziehen.

**Eigener Abholer:** Er gehört zum Games Claimer. `BrowserStores` entscheidet, welche Stores dessen Container braucht, alle anderen übernimmt `StoreClaimer`, solange der Bot an ist. `EpicClient` und `GogClient` sprechen wie die Launcher der Stores, nichts davon ist dokumentiert. Schlägt einer fehl, erst die Antwort ansehen (geloggt werden nur Status und Gründe, nie Inhalte). Den Login bei Epic beginnt `requestCode`. Gibt Epic keinen Code heraus, bleibt der Weg über die Adresse. Captchas nie umgehen: Dann bekommt der Nutzer den Link. Ein neuer Store ist eine Klasse, die `OwnStore` umsetzt, sofern er einen Login für Programme hat, dazu `needsBrowser = false` in `GameStore` und `isDirect` in `stores.ts`.

**Tiefenrausch (`mine`):** Preise und Werte stehen in `Mine`. Der Browser rechnet zwischen zwei Antworten mit (`mine-game.ts`), das letzte Wort hat der Server. Ein neuer Skill ist eine Zeile in `MinePerk`, eine Belohnung eine in `MineReward`, dazu Name und Bild in der Oberfläche.

**Etwas gibt Coins:** Wert in `CoinSource`, in der Oberfläche eine Zeile in `GROUPS` in `coin-panel.ts`. Abziehen nur mit `Coins.spend` in derselben Transaktion.

**Neue Rolle (z. B. Support):** Zeile in `UserRole` mit ihren Rechten aus `Permission`. In der Oberfläche ihr Name unter `roles` in `i18n` und eine Auswahl in der Nutzerliste, die bisher nur zwischen Admin und Nutzer umschaltet. Der Code fragt immer nach Rechten (`user.can(…)`), nie nach Rollen.

**Etwas aus einem laufenden Bot auswerten:** `InstanceWatcher` implementieren. Dateien der Bots nur über `BotFiles.readJson` lesen.

**API geändert:** `/api/openapi.json` in die Weboberfläche übernehmen und dort `npm run gen-api` ausführen.

## Sicherheit

- Nur der Wächter (`GuardServer`, Container `guard`) hat den Docker-Socket. Was er erlaubt, steht in `DockerRules`, was fest ist, in `DockerRunArguments`. Beides nie lockern, um eine Funktion einfacher zu machen. Neue Docker-Aufrufe brauchen eine `GuardOperation` mit eigener Prüfung.
- Bots und Backend laufen als Nutzer 10001. Die eine Ausnahme ist der Twitch-Drops-Miner: root mit fünf Capabilities, weil sein Login-Browser sonst nicht startet. Das entscheidet `DockerRules.userOf` am Image, das Backend kann es nicht verlangen.
- In die Ordner der Bots schreibt nur der Wächter (`BotFolders`). Den Ordner der Drops-Miner liest auch nur er.
- Jeder Bot hat ein eigenes Netz (`BotNetworks`). Nie zwei Bots in ein gemeinsames legen: `enable_icc=false` wirkt nicht auf jedem Server.
- Die Oberflächen der Bots gibt es nur auf `BOT_UI_PORT`, nie unter der Adresse des Panels (`BotUiAccess`, `Caddyfile`). Ihre Scripts könnten sonst den Login aus dem `localStorage` lesen.
- Ordner von Bots, die es nicht mehr gibt, nur beiseitelegen (`setFolderAside`), nie sofort löschen.
- Alles, was aus einem Bot kommt (Dateien, Ausgabe, Weboberfläche), ist nicht vertrauenswürdig. Keinen Links in seinen Ordnern folgen, Größen begrenzen.
- Eingaben der Nutzer nur als JSON in `twitch-points.py` einsetzen.
- Die Weboberfläche eines Bots darf nur sein Besitzer öffnen, auch kein Admin.
- Keine Zugangsdaten loggen oder committen. `.env` und `data` sind in `.gitignore`.

## Version veröffentlichen

1. In beiden Repos dieselbe Nummer eintragen: `build.gradle.kts` hier, `package.json` samt Lockfile und `openapi.json` in der Weboberfläche.
2. Pushen und warten, bis beide CI-Läufe grün sind.
3. In beiden Repos `git tag -a v1.2.3 -F notizen.md --cleanup=verbatim` setzen und den Tag pushen. Die CI baut die Images `1.2.3` und legt den Release mit diesem Text an.

## Auf dem Server

- Installationen liegen meist in `/opt/lootpanel` und nutzen fertige Images. Jeder Push auf `main` baut neue und veröffentlicht sie (`.github/workflows/ci.yml`). Zum Entwickeln beide Repos in einen anderen Ordner klonen.
- Vor Eingriffen ein Backup machen (Admin → Server). `data` und das Volume `postgres-data` nie löschen.
- Die Historie von `main` nicht umschreiben: Updates laufen mit `--ff-only`.

```bash
cd /opt/lootpanel
sudo docker compose ps
sudo docker compose logs -f api
sudo docker compose exec db psql -U lootpanel    # Datenbank
sudo docker ps --filter name=miner-              # die Bots
sudo docker compose logs guard                   # was der Wächter abgelehnt hat
sudo docker compose pull && sudo docker compose up -d   # Update
```

## Noch nicht mit echten Konten getestet

Beim ersten Einsatz auf dem Server prüfen:

- [ ] Twitch-Login des Punkte-Miners, danach Punkte und „Live“ auf der Detailseite
- [ ] Ein Drop, den der Punkte-Miner abholt, in der Liste des Bots
- [ ] Login im Drops-Miner und ein abgeholter Drop in der Liste
- [ ] Kick-Login mit der Handy-App und mit Token, danach die Vorschläge bei den Spielen und ein abgeholter Drop
- [x] Steam-Login mit QR-Code und eine abgeholte Karte
- [ ] Pausieren des Steam-Bots
- [ ] Ein Gratisspiel, das der Steam-Bot holt
- [ ] Ein Sparziel, das erreicht wird, und die Meldung, wenn ein Punkte-Bot nichts bekommt
- [ ] „Abos zuerst“ beim Punkte-Miner und die neuen Einstellungen des Kick-Miners
- [ ] Logins bei den Stores des Games Claimers und ein abgeholtes Spiel
- [x] Epic-Konto verbinden, ein Spiel abholen, Login nach einigen Stunden noch gültig
- [ ] Epic-Login mit Bestätigen: danach ein Spiel abholen und Login nach einigen Stunden noch gültig
- [ ] GOG-Konto verbinden: Nimmt GOG den Login von Galaxy beim Abholen an? Sonst steht „GOG answers“ oder „GOG refuses“ im Log
- [ ] Handyspiele und 100-%-Rabatte bei Epic
- [ ] Games Claimer nur mit Epic und GOG: Sein Container wartet dann nur
- [ ] Punkte-Bot, der nur läuft, wenn jemand live ist
- [ ] DLCs und Handyspiele im Games Claimer
- [ ] Discord-Nachricht
- [ ] Benachrichtigung auf einem Android-Handy und einem iPhone
- [ ] HTTPS-Zertifikat mit eigener Domain
- [ ] Zweiter Port für die Bot-Oberflächen hinter Apache
- [ ] Eigenes Netz mit `docker-network/setup.sh`, Webserver davor
