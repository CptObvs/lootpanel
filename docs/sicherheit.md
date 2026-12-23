[← LootPanel](../README.md)

# Sicherheit und Daten

**Nur Leute einladen, denen du vertraust.** Der Browser im Container kann alles erreichen, was der Server erreicht, zum Beispiel Geräte im Heimnetz.

## Absicherung

- Die Weboberfläche eines Bots kann nur sein Besitzer öffnen, auch Admins nicht: Ihr Inhalt könnte sonst deren Login stehlen.
- Bots laufen ohne Root-Rechte-Ausweitung, mit minimalen Capabilities, RAM- und Prozesslimit und in einem Netz, in dem sie sich gegenseitig nicht erreichen.
- Die Oberflächen der Bots hängen nur an `127.0.0.1` und sind ausschließlich über den angemeldeten Proxy erreichbar.
- Die Datenbank ist nur auf dem Server selbst erreichbar und hat ein zufälliges Passwort.
- Das Backend steuert Docker und hat damit volle Kontrolle über den Server.
- Fünf Aufrufe unbekannter Pfade in 60 Sekunden sperren eine IP für eine Stunde. Typische Scanner-Pfade wie `/.env` sperren sofort (`IP_BAN_*`).

## Was gespeichert wird

- Die Datenbank enthält nur Nutzer samt Discord-Webhook, Einladungscodes, Bots, IP-Sperren, Regeln, eingelöste Codes und die Kanalpunkte: eine Zeile pro Streamer und Tag.
- Besucher-IPs für den Admin-Bereich liegen nur im Arbeitsspeicher (höchstens 1.000). Mit der Regel „Länder der Besucher anzeigen“ fragt das Backend ihr Land bei ipwho.is ab; ohne sie nicht.
- Für die Update-Prüfung fragt das Backend GitHub und die Docker-Registries ab. `UPDATE_CHECK_CRON=-` schaltet sie ab.
- Bilder der Spiele holt das Backend bei Epic Games, GOG und Steam, einmal je Spiel, und speichert sie in `data/covers`. Der Browser fragt nur den eigenen Server.
- Geloggt werden nur Änderungen von Admins, keine anderen API-Aufrufe.
- Die Konsolenausgabe ist auf `MINER_LOG_MAX_MB` (5 MB) je Bot begrenzt. Sie bleibt nach dem Stoppen bis zum nächsten Start lesbar.
