[← LootPanel](../README.de.md)

# Betrieb

Alle Befehle laufen in `/opt/lootpanel`.

- [Games Claimer](#games-claimer)
- [Admin-Bereich](#admin-bereich)
- [Updates](#updates)
- [Backups und Umzug](#backups-und-umzug)
- [Passwort vergessen](#passwort-vergessen)
- [Punkte-Miner austauschen](#punkte-miner-austauschen)
- [Kick-Drops](#kick-drops)
- [Steam-Karten](#steam-karten)

## Games Claimer

Ein Bot holt für alle ausgewählten Stores ab. „Einloggen“ anklicken: LootPanel führt durch jeden Store, bei [Epic und GOG](#epic-und-gog) im eigenen Browser, sonst in dem des Bots. Nach dem letzten Store startet der Bot von selbst.

- **Jeder Store hat ein eigenes Browserprofil.** Ein Login im Fenster eines anderen Stores geht verloren.
- **Solange ein Login offen ist, holt der Bot nichts ab.** Bleibt er liegen, macht der Bot nach der Wartezeit aus den Einstellungen (30 Minuten) weiter.
- **Im Store „Angemeldet bleiben“ ankreuzen,** sonst gilt der Login oft nur kurz. Beim Schließen wartet LootPanel bis zu einer halben Minute, weil der Browser neue Logins erst dann speichert. `DOCKER_STOP_TIMEOUT` in `.env` darf deshalb nicht unter 45 liegen.
- **Läuft ein Login später ab,** meldet sich der Bot, und die Seite zeigt den Store wieder an.

Passwörter für die Stores speichert LootPanel nicht, nur die Browser-Sitzung im Datenordner des Bots und bei Epic und GOG den Login, verschlüsselt in der Datenbank.

Jeder stellt seinen Bot selbst ein:

- **Stores:** Epic Games, Prime Gaming, GOG und Steam. Wer früher einen anderen gewählt hat, behält ihn.
- **Zeitplan:** alle paar Stunden oder jeden Tag zu einer festen Uhrzeit. Admins legen den kürzesten Abstand unter „Regeln“ fest.
- **Pro Store:** DLCs bei Steam, Epic und Microsoft, Handyspiele für Android und iOS bei Epic. Steam lässt sich auf die Aktionen beschränken, die GamerPower listet. DLCs, zu denen das Hauptspiel fehlt, überspringt der Bot bei Steam und Epic. Ist das Hauptspiel bei Steam kostenlos, holt er es mit.
- **Login:** wie lange der Bot wartet.

Worüber LootPanel jemanden benachrichtigt, stellt jeder über die Glocke ein. Das gilt für Push und Discord. Der Games Claimer schreibt nicht mehr selbst an Discord, sobald er einmal neu gestartet wurde.

Gratisspiele bei Steam kann auch der Steam-Bot holen, ganz ohne Browser. Einschalten lässt es sich in seinen Einstellungen.

Änderungen gelten ab dem nächsten Start des Bots, bei Epic und GOG sofort. Bei Steam holt er nur Bezahlspiele, die gerade zu 100 % reduziert sind. Codes, zum Beispiel von Prime Gaming, stehen in der Liste und lassen sich als eingelöst abhaken. An jeden Code, der nach drei Tagen noch offen ist, erinnert LootPanel einmal um 18 Uhr, bei Legacy Games schon nach einem Tag.

Fragt ein Store beim Abholen nach einem Captcha, zeigt das Panel „Captcha lösen“ an und öffnet das Browserfenster des Bots. Bei Epic nutzt der Bot diesen Browser nicht mehr, weil dort fast immer eins kam. `DOCKER_TIMEZONE` muss zur Zeitzone des Internetanschlusses passen. Automatisiertes Abholen kann gegen die Nutzungsbedingungen der Stores verstoßen, das Risiko trägt der Account.

### Epic und GOG

Bei diesen beiden braucht der Bot keinen Browser: LootPanel holt dort selbst ab, alle 15 Minuten, solange der Bot läuft. Einmal einloggen reicht. Den Login erneuert LootPanel, solange der Store ihn annimmt. Endet er, kommt eine Nachricht.

- **Epic:** Hinweis bestätigen, Epic öffnen, einloggen und bestätigen. LootPanel merkt das selbst. Vielleicht nennt Epic dabei „Fortnite“, das ist richtig so. Nie einen Link bestätigen, den jemand anderes geschickt hat: Sonst holt LootPanel die Spiele für dessen Nutzer ab.
- **GOG:** Hinweis bestätigen, GOG öffnen und einloggen. Danach erscheint eine leere Seite. Ihre Adresse gehört in das Feld darunter, dann verbindet sich LootPanel.

Gut zu wissen:

- **Die Stores sehen das nicht vor.** LootPanel meldet sich so an wie Programme von Epic oder GOG Galaxy. Eine Sperre ist unwahrscheinlich, aber möglich.
- **Store abwählen trennt das Konto.** Zurück geht es nur mit einem neuen Login.
- **Mehr von Epic:** Handyspiele sind an, alles mit 100 % Rabatt lässt sich dazunehmen. DLCs holt nur der Browser des Bots.
- **Captchas löst LootPanel nicht.** Verlangt ein Store eins, kommt eine Nachricht. In der Liste des Bots führt der Titel des Spiels dann zum Store.
- **Letzter Aufruf:** Endet ein Spiel in weniger als zwölf Stunden und LootPanel hat es noch nicht bekommen, sagt es dir einmal Bescheid.
- **Gekauft wird nie etwas.** Bei Epic prüft LootPanel direkt vor dem Abholen, ob das Spiel 0 € kostet. Bei GOG holt es nur das Geschenk der Startseite.
- **GOG schickt Werbung:** Wer ein Geschenk abholt, stimmt Mails zu. Abstellen lässt sich das im GOG-Konto.
- **Von früher:** Wer bei GOG noch im Browser des Bots eingeloggt ist, kann es bleiben. „Neu einloggen“ wechselt. Bei Epic ist der neue Login einmal nötig.

## Kanalpunkte

- **Sparziele:** Auf der Seite eines Punkte-Bots eine Belohnung des Kanals aussuchen oder eine Zahl eintippen. LootPanel schätzt, wie lange es noch dauert, und meldet sich, sobald es reicht. Einlösen musst du selbst.
- **Läuft, bekommt aber nichts:** Ist jemand live und drei Stunden lang kommt kein Punkt dazu, steht das beim Bot und du bekommst eine Nachricht. Oft hilft ein Neustart. Twitch zählt pro Konto nur zwei Streams, auch die, die du selbst schaust.
- **„Gibt es nicht mehr“** neben einem Streamer: Twitch kennt den Namen nicht. Meist hat der Kanal einen neuen.
- **Login:** Ein Code gilt 30 Minuten, danach zeigt LootPanel von selbst einen neuen. Eine Nachricht kommt nur beim ersten. Nimmt Twitch den Login später nicht mehr an, fragt der Bot spätestens nach einer Stunde nach einem neuen.
- **Der Drops-Miner „ist nicht bei Twitch eingeloggt“:** „Miner öffnen“ anklicken und dort neu einloggen. Bis dahin bringt er keine Coins.
- **„Twitch kennt deinen Namen nicht“:** Der Twitch-Name des Bots ist falsch geschrieben oder du hast ihn geändert. Leg den Bot mit dem richtigen Namen neu an.

## Coins, Casino und Shop

Coins sind die Währung von LootPanel, keine Kanalpunkte. Es gibt sie für laufende Bots, für Beute, die tägliche Truhe, den Daily Code und die ersten 20 Truhen am Tag in „Goldrausch“. Bots, die nur laufen, wenn es sich lohnt, bringen doppelt so viele. Kaufen oder auszahlen kann man Coins nicht.

**Alles verspielt?** Mit weniger als 10 Coins öffnet im Casino die Säuremine: Steine umdrehen, Coins einstecken und rechtzeitig gehen. Säure frisst die halbe Beute, 5 Coins bleiben immer. Danach ist eine halbe Stunde Pause.

Admins können Coins schenken: „Admin → Nutzer“, im Menü des Nutzers.

**Roulette** spielen alle an einem Tisch. Der erste Einsatz startet eine Minute, dann dreht das Rad. Sind alle bereit, dreht es sofort.

**Im Shop** gibt es:

- **Extras:** Das Streak-Schild rettet die Serie bei der Truhe, die Goldader bringt Gold in „Goldrausch“, das Megafon lässt eine Nachricht eine Stunde lang oben auf jeder Seite durchlaufen, das Abzeichen steht einen Tag neben dem Namen.
- **Icons und Farben** für den eigenen Namen.
- **Keys und andere Belohnungen:** Admins legen sie unter „Admin → Shop“ an. Codes aus der eigenen Beute gibt man in der Liste des Games Claimers mit „Weitergeben“ weiter, auch kostenlos. Andere Keys sind erst nach einer Freigabe zu sehen. Geht ein Key nicht, lässt sich der Kauf dort erstatten.

## Goldrausch

Ein Spiel zum Nebenherlaufen unter „Community“: Truhen aufschlagen, vom Gold Werkzeug und Helfer kaufen, immer tiefer graben. Das Gold gilt nur dort. Helfer arbeiten ohne dich vier Stunden weiter, und laufende Bots machen sie schneller. Ab Truhe 25 kann man in eine neue Grube ziehen und bekommt Sterne für den Skilltree, der bleibt. Jede zehnte Truhe ist ein Tresor und bringt beim ersten Mal Sterne. Tiefe Truhen schalten einmalig Coins, Icons und Farben frei.

**Zusammen** graben alle am gemeinsamen Schacht: Jede Truhe zählt einen Meter, Coins machen es schneller. Ist eine Ebene geschafft, bekommen alle Helfer 25 Coins und einen Stern.

## Admin-Bereich

- **Alles prüfen** testet auf einen Klick Docker, Datenbank, Speicherplatz, Arbeitsspeicher, Internet, Backups, Passwort, Bots und Updates. Das läuft auch jede Nacht.
- **Selbstheilung:** Stürzt ein Bot immer wieder ab, reagiert er zehn Minuten nicht mehr oder verschwindet sein Container, startet LootPanel ihn neu: nach 1, 5, 15, 60 und 180 Minuten. Erst wenn das alles nichts hilft, bleibt er stehen, und sein Besitzer bekommt eine Nachricht. „Stoppen“ beendet die Versuche. Auch das Backend selbst startet neu, wenn es fünf Minuten lang nicht antwortet.
- **Laufzeit:** Ein Bot läuft 30 Tage und stoppt dann von selbst, damit vergessene Bots den Server nicht belasten. Sein Besitzer kann ihn vorher verlängern oder danach neu starten, Logins und Daten bleiben. Ein Neustart verlängert nicht. Die Dauer steht unter „Regeln“, leer heißt unbegrenzt.
- **Regeln** gelten für alle: Bots pro Nutzer, Arbeitsspeicher pro Bot, Laufzeit, Such-Intervall, Anzahl der Backups. Sie stehen in der Datenbank, nicht mehr in der `.env`.
- **Server** zeigt Backups, Speicherplatz, Besucher und das Log. Dort steht auch, welcher Admin was geändert hat.
- **Speicherplatz:** Bots derselben Art teilen sich ein Programm, es liegt nur einmal auf der Platte. Alte Versionen verschwinden von selbst. Beim Stoppen leert LootPanel den Cache der Browser, die Logins bleiben.
- **Aufräumen** entfernt die Container von Bots, die es nicht mehr gibt. Ihre Ordner mit den Logins landen in `data/instances/.removed` und werden erst nach 30 Tagen gelöscht. Taucht der Bot vorher durch ein Backup wieder auf, bekommt er beim nächsten Start seinen Ordner zurück.

## Updates

Jede Nacht um 5 Uhr (`UPDATE_CHECK_CRON`) prüft das Backend zwei Dinge:

- **Bots:** Neuere Docker-Images werden heruntergeladen und nicht mehr benötigte Versionen gelöscht. Laufende Bots wechseln erst beim Neustart auf die neue Version, einzeln oder alle zusammen per Klick. Auf Wunsch geschieht das direkt nach der nächtlichen Prüfung (Regel „Bots selbst aktualisieren“).
- **LootPanel selbst:** Unter „Updates“ stehen neue Commits auf GitHub.

LootPanel aktualisierst du auf dem Server. Bots laufen dabei weiter:

```bash
cd /opt/lootpanel
sudo docker compose pull
sudo docker compose up -d
```

Selten ändert sich auch die `compose.yaml`. Vorher neu laden schadet nie: mit `sudo git pull --ff-only` in einem geklonten Ordner, sonst mit dem `curl` aus der [Installation](../README.de.md#installation).

Was neu ist, steht bei den [Versionen](https://github.com/CptObvs/lootpanel/releases). `latest` ist immer der neueste Stand. Wer bei einer Version bleiben will, ersetzt es in der `compose.yaml` bei `lootpanel` und `lootpanel-web` durch dieselbe Nummer, zum Beispiel `1.0.0`. Die Seite „Updates“ kennt dann den installierten Stand nicht, und alte Images löschst du selbst mit `sudo docker image rm`.

Alte Images von LootPanel löscht es selbst, spätestens einen Tag nach dem Update.

Mit `DOCKER_PULL_ON_START=false` bleiben auch bei der Prüfung alle Bot-Images, wie sie sind.

## Backups und Umzug

Jede Nacht landet eine Kopie der Datenbank in `data/backups`. Im Admin-Bereich unter „Server“ lassen sich Kopien auch sofort erstellen, herunterladen und zurückspielen. Sie enthalten Zugangsdaten wie Webhooks, Kick-Tokens und Passwort-Hashes. Die Ordner der Bots mit ihren Logins (`data/instances`) gehören nicht dazu.

**Beim Zurückspielen** stoppt LootPanel vorher alle Bots und sichert den jetzigen Stand. Danach gelten die Passwörter, Rollen und Sperren aus dem Backup, und alle müssen sich neu anmelden. Die Bots startest du selbst wieder. Sperren und neue Passwörter, die seit dem Backup dazukamen, musst du noch einmal setzen.

**Auf einen neuen Server umziehen:** dort installieren, `data/instances`, `data/push-key` (falls vorhanden, für die Benachrichtigungen) und eine Datei aus `data/backups` an dieselben Stellen kopieren, `sudo docker compose restart api` ausführen und das Backup im Admin-Bereich zurückspielen.

**Alles selbst sichern:** den Ordner `data` und die Datei `.env` an einen anderen Ort kopieren.

## Passwort vergessen

Auf der Login-Seite kann man ein neues Passwort anfragen und dabei angeben, wohin es soll, etwa eine Mail-Adresse. Die Anfrage steht unter Admin → Nutzer. LootPanel verschickt nichts selbst: Der Admin setzt das Passwort zurück und schickt es von Hand. **Vorher prüfen, ob die Adresse wirklich zu dem Nutzer gehört,** denn anfragen kann jeder.

Kommt auch der Admin nicht mehr hinein:

1. In `.env` die Zeile `RESET_PASSWORD_FOR=admin` ergänzen (oder einen anderen Nutzernamen).
2. `sudo docker compose up -d --wait` ausführen und das neue Passwort lesen: `sudo cat data/initial-password.txt`
3. Die Zeile wieder löschen und `sudo docker compose up -d` ausführen. Sonst gibt es bei jedem Start ein neues Passwort.

In derselben Datei steht nach der Installation das erste Passwort. Sie verschwindet, sobald es geändert wird.

## Punkte-Miner austauschen

LootPanel nutzt den Fork von mpforce1, weil das [Original](https://github.com/rdavydov/Twitch-Channel-Points-Miner-v2) seit Juli 2026 nicht mehr aktualisiert wurde und keine Drops mehr findet. Andere Forks mit derselben `run.py` gehen auch:

1. In `.env` die Zeile `POINTS_DOCKER_IMAGE` ändern, zum Beispiel auf `rdavidoff/twitch-channel-points-miner-v2:latest` (Original) oder `ghcr.io/armi1014/twitch-channel-points-miner-v2:latest`.
2. `sudo docker compose up -d` ausführen und die Bots neu starten.

## Kick-Drops

Der Login geht mit der Kick-App auf dem Handy oder mit einem Token. Mit der App: Bot starten, „Code anzeigen“ anklicken, den QR-Code scannen und den Code bestätigen. Er gilt fünf Minuten. Manche Drops gibt es nur mit einem verknüpften Spielkonto, das musst du einmalig selbst verknüpfen. Dreht sich die App nach dem Scannen im Kreis, hilft der Login mit Token.

Der Bot läuft nur, solange es Drops für seine Spiele gibt. LootPanel fragt Kick alle zehn Minuten nach offenen Kampagnen, stoppt den Bot, sobald er alles davon hat, und startet ihn bei neuen wieder. Frühestens nach 15 Minuten, damit Zeit für den Login bleibt. Ohne ausgewählte Spiele zählt jede Kampagne, dann läuft er fast immer. Auf der Seite des Bots lässt sich das unter „Spiele“ abschalten.

Das Image ist in `.env` mit `KICK_DOCKER_IMAGE` auf eine Version festgelegt, die zu LootPanel passt. Neue Versionen kommen mit den Updates von LootPanel.

## Steam-Karten

Der Bot lässt Steam glauben, dass deine Spiele laufen, und sammelt so ihre Karten. Installiert wird nichts, auf deinem PC läuft auch nichts.

> [!WARNING]
> Die [Nutzungsbedingungen von Steam](https://store.steampowered.com/subscriber_agreement/) verbieten Bots. Sperren deswegen sind selten, ausschließen können sie auch die [Entwickler von ArchiSteamFarm](https://github.com/JustArchiNET/ArchiSteamFarm/wiki/FAQ) nicht. Das Risiko trägt dein Account.

**Einloggen:** Bot mit deinem Steam-Accountnamen anlegen, „QR-Code anzeigen“ anklicken und den Code in der Steam-App unter Steam Guard scannen. Dein Passwort braucht LootPanel nie. Ohne die Steam-App geht es nicht.

- **Spiele:** Jedes lässt sich einzeln an- und ausschalten, das gilt sofort. Neue nimmt der Bot dazu, wenn du das nicht abschaltest.
- **Zum Spielen „Pausieren“ anklicken.** Startest du ein Spiel, wartet der Bot meistens auch von selbst.
- **Rückgabe schützen:** Gekaufte Spiele fasst der Bot erst an, wenn du sie nicht mehr zurückgeben kannst.
- **Keine Karten?** Eingeschränkte Accounts, die noch keine 5 US-Dollar bei Steam ausgegeben haben, bekommen keine.

Pro Steam-Account geht ein Bot, pro Server gehen höchstens zehn. Von mehr rät ArchiSteamFarm ab, weil alle dieselbe IP-Adresse haben. Loggen sich viele auf einmal ein, sperrt Steam die Adresse manchmal kurz, dann versucht es der Bot nach etwa 25 Minuten wieder.

Das Image ist in `.env` mit `STEAM_DOCKER_IMAGE` auf eine Version festgelegt, die zu LootPanel passt. Neue Versionen kommen mit den Updates von LootPanel.
