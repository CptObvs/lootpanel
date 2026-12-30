[← LootPanel](../README.de.md)

# Sicherheit und Daten

**Nur Leute einladen, denen du vertraust.** Der Browser im Container kann alles erreichen, was der Server erreicht, zum Beispiel Geräte im Heimnetz.

## Absicherung

- Die Weboberfläche eines Bots kann nur sein Besitzer öffnen, auch Admins nicht: Ihr Inhalt könnte sonst deren Login stehlen.
- Die Oberflächen der Bots haben einen eigenen Port (`BOT_UI_PORT`). Für den Browser ist das eine andere Website, deshalb kommen ihre Scripts nicht an den Login von LootPanel. Unter der normalen Adresse lassen sie sich nicht öffnen.
- Wer sein Passwort ändert, gesperrt wird oder seinen Bot verliert, fliegt nach höchstens 20 Sekunden auch aus offenen Bot-Oberflächen.
- Bots, Backend, Weboberfläche und Datenbank laufen nicht als root und ohne Capabilities. Nur Caddy darf zusätzlich Ports unter 1024 öffnen.
- **Ausnahme: der Twitch-Drops-Miner.** Er ist in seinem Container root, weil er seinen Login-Browser als eigenen Nutzer startet und sonst keinen Login zulässt. Er bekommt nur `CHOWN`, `DAC_OVERRIDE`, `KILL`, `SETGID` und `SETUID` und kann keine weiteren Rechte erlangen (`no-new-privileges`). Das entscheidet der Wächter allein am Image. Seinen Datenordner kann nur root lesen.
- Bots haben ein RAM- und Prozesslimit. Jeder läuft in einem eigenen Netz und erreicht die anderen nicht. Das klappt auch auf Servern ohne `br_netfilter`, etwa mit OpenVZ, und ohne `DOCKER_IGNORE_BR_NETFILTER_ERROR`.
- Die Oberflächen der Bots hängen nur an `127.0.0.1` und sind ausschließlich über den angemeldeten Proxy erreichbar.
- Die Datenbank ist nur auf dem Server selbst erreichbar und hat ein zufälliges Passwort.
- **Zugriff auf Docker hat nur ein kleiner Wächter** (`guard` in der `compose.yaml`). Er läuft als root, hat kein Netzwerk und nimmt nur Aufträge des Backends an: Bots starten, stoppen, löschen und ihre Ausgabe lesen. Image, Name, Ordner und Port prüft er, Netz, Nutzer und Rechte legt er selbst fest. Ein übernommenes Backend kann so keine anderen Container starten und keine fremden Ordner einbinden.
- In die Ordner der Bots schreibt nur der Wächter. Das Backend kann sie lesen, bis auf die der Twitch-Drops-Miner. Aus denen gibt ihm der Wächter nur die Liste der Drops und die Größe.
- Beim Start läuft einmal `setup` als root, ohne Netzwerk. Es gibt Dateien älterer Versionen an den neuen Nutzer weiter.
- **Ohne Einladungscode** lässt sich nur ein Zugang anfragen. Er gilt erst, wenn ein Admin ihn freischaltet. Pro Netz sind zehn Anfragen am Tag möglich, insgesamt höchstens 50 offene für Zugänge und 50 für Passwörter. Dabei verrät LootPanel, ob ein Name schon vergeben ist, bei vergessenen Passwörtern nicht.
- Fünf Aufrufe unbekannter Pfade der API in 60 Sekunden sperren eine IP für eine Stunde. Einstellen lässt sich das mit `IP_BAN_*`.

## Was gespeichert wird

- Die Datenbank enthält nur Nutzer samt Discord-Webhook und letztem Besuch, Einladungscodes, Bots samt Kick-Token und Steam-Accountnamen, bei Steam auch Spiele, Karten und geholte Gratisspiele, IP-Sperren, Regeln, eingelöste Codes und die Kanalpunkte: eine Zeile pro Streamer und Tag. Dazu kommen offene Anfragen nach Zugang oder Passwort (höchstens 30 Tage), die geöffneten Truhen, die Versuche beim Schloss des Tages, der Stand in „Tiefenrausch“, die Sparziele, die Tage mit einem Besuch und der Chat, dessen Nachrichten nach 30 Tagen gelöscht werden.
- In der Rangliste und im Chat sehen alle Nutzer den Namen, das Level und die Beute der anderen, aber nicht deren Bots.
- Besucher-IPs für den Admin-Bereich und der Name, der sich von dort zuletzt angemeldet hat, liegen nur im Arbeitsspeicher (höchstens 1.000). Mit der Regel „Länder der Besucher anzeigen“ fragt das Backend ihr Land bei ipwho.is ab; ohne sie nicht.
- Für die Update-Prüfung fragt das Backend GitHub und die Docker-Registries ab. `UPDATE_CHECK_CRON=-` schaltet sie ab.
- Bilder der Spiele holt das Backend bei Epic Games, GOG und Steam, einmal je Spiel, und speichert sie in `data/covers`. Der Browser fragt nur den eigenen Server. Die Listen der Gratisspiele bei Epic, GOG und GamerPower und der Kampagnen bei Kick ruft das Backend ohne Angaben zu Nutzern ab. Nur für Handyspiele und Rabatte bei Epic schickt es das Land des verbundenen Kontos mit.
- Von einem verbundenen Konto bei Epic oder GOG speichert LootPanel Name, Land, Kennung und den Login, nicht das Passwort. Der Login ist verschlüsselt, der Schlüssel steht nicht in der Datenbank. „Trennen“ löscht ihn und meldet ihn bei Epic ab. GOG bietet das nicht an, dort läuft er von allein aus.
- Im Shop angebotene Keys stehen lesbar in der Datenbank und in Backups. Zu sehen bekommt sie nur, wer sie kauft oder angeboten hat.
- Für Bots, die nur laufen, wenn jemand live ist, fragt das Backend Twitch nach den Streamern, ohne Angaben zu Nutzern.
- Den Steam-Login behält nur der Bot, verschlüsselt mit einem Schlüssel, der nicht in seinem Ordner liegt. Ein Passwort fragt LootPanel nie ab.
- Geloggt werden nur Änderungen von Admins, keine anderen API-Aufrufe.
- Die Konsolenausgabe ist auf `MINER_LOG_MAX_MB` (5 MB) je Bot begrenzt. Sie bleibt nach dem Stoppen bis zum nächsten Start lesbar.
