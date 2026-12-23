[← LootPanel](../README.md)

# Sicherheit und Daten

**Nur Leute einladen, denen du vertraust.** Der Browser im Container kann alles erreichen, was der Server erreicht, zum Beispiel Geräte im Heimnetz.

## Absicherung

- Die Weboberfläche eines Bots kann nur sein Besitzer öffnen, auch Admins nicht: Ihr Inhalt könnte sonst deren Login stehlen.
- Bots, Backend, Weboberfläche und Datenbank laufen nicht als root und ohne Capabilities. Nur Caddy darf zusätzlich Ports unter 1024 öffnen.
- Bots haben ein RAM- und Prozesslimit und laufen in einem Netz, in dem sie sich gegenseitig nicht erreichen.
- Die Oberflächen der Bots hängen nur an `127.0.0.1` und sind ausschließlich über den angemeldeten Proxy erreichbar.
- Die Datenbank ist nur auf dem Server selbst erreichbar und hat ein zufälliges Passwort.
- **Zugriff auf Docker hat nur ein kleiner Wächter** (`guard` in der `compose.yaml`). Er läuft als root, hat kein Netzwerk und nimmt nur Aufträge des Backends an: Bots starten, stoppen, löschen und ihre Ausgabe lesen. Image, Name, Ordner und Port prüft er, Netz, Nutzer und Rechte legt er selbst fest. Ein übernommenes Backend kann so keine anderen Container starten und keine fremden Ordner einbinden.
- In die Ordner der Bots schreibt nur der Wächter. Das Backend kann sie lesen.
- Beim Start läuft einmal `setup` als root, ohne Netzwerk. Es gibt Dateien älterer Versionen an den neuen Nutzer weiter.
- Fünf Aufrufe unbekannter Pfade in 60 Sekunden sperren eine IP für eine Stunde. Typische Scanner-Pfade wie `/.env` sperren sofort (`IP_BAN_*`).

## Was gespeichert wird

- Die Datenbank enthält nur Nutzer samt Discord-Webhook, Einladungscodes, Bots samt Kick-Token, IP-Sperren, Regeln, eingelöste Codes und die Kanalpunkte: eine Zeile pro Streamer und Tag.
- Besucher-IPs für den Admin-Bereich liegen nur im Arbeitsspeicher (höchstens 1.000). Mit der Regel „Länder der Besucher anzeigen“ fragt das Backend ihr Land bei ipwho.is ab; ohne sie nicht.
- Für die Update-Prüfung fragt das Backend GitHub und die Docker-Registries ab. `UPDATE_CHECK_CRON=-` schaltet sie ab.
- Bilder der Spiele holt das Backend bei Epic Games, GOG und Steam, einmal je Spiel, und speichert sie in `data/covers`. Der Browser fragt nur den eigenen Server.
- Geloggt werden nur Änderungen von Admins, keine anderen API-Aufrufe.
- Die Konsolenausgabe ist auf `MINER_LOG_MAX_MB` (5 MB) je Bot begrenzt. Sie bleibt nach dem Stoppen bis zum nächsten Start lesbar.
