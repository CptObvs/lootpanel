# Entscheidungen

Was für LootPanel überlegt wurde und warum es drin ist oder nicht. Neue Entscheidungen kommen oben in ihre Tabelle. Bevor du etwas aus „Nicht eingebaut“ vorschlägst, lies den Grund: Oft gilt er noch.

Wie einzelne Änderungen gebaut sind, steht in den `design.md` unter [`openspec/changes/archive`](../openspec/changes/archive).

## Eingebaut

| Seit | Was | Warum |
|---|---|---|
| 1.2.0 | Login-Browser des Games Claimers mit `--ignore-gpu-blocklist` | Ohne Grafikkarte fehlte ihm WebGL, das der Bot selbst für Epic einschaltet. Der Browser gibt sich nicht als etwas anderes aus. Rechenzentren vertraut Epic trotzdem weniger als Hausanschlüssen |
| 1.2.0 | DLCs und Extras in „Gerade gratis“ | GamerPower liefert sie mit. Playtests, Betas und Apps bleiben weg |
| 1.2.0 | Eine Erinnerung pro Code, drei Tage nachdem er kam | Codes laufen ab. Öfter wäre lästig |
| 1.2.0 | Benachrichtigungen öffnen den richtigen Bot, ein Schalter je Art | Gilt für Push und Discord zusammen, sonst wären es doppelt so viele Schalter |
| 1.1.0 | Steam-Karten mit [ArchiSteamFarm](https://github.com/JustArchiNET/ArchiSteamFarm) | Läuft ohne Bildschirm mit etwa 75 MB. Steam verbietet Bots, Sperren sind aber selten. Deshalb nur mit bestätigtem Hinweis und höchstens zehn pro Server |
| 1.1.0 | Steam-Login nur per QR-Code | So sieht LootPanel kein Passwort. Accounts ohne Steam-App bleiben außen vor |
| 1.0.0 | Drops des Punkte-Bots über einen Hook in `claim_drop` | Die Ausgabe des Miners nennt weder Kampagne noch Spiel |
| 1.0.0 | Liste aller Gratisspiele von [GamerPower](https://www.gamerpower.com/api-read) | Kostenlos und ohne Schlüssel. Verlangt einen sichtbaren Link. Keine Bilder, damit GamerPower keine Besucher-IPs sieht |
| 1.0.0 | Epic zusätzlich per Link im eigenen Browser | Bots bekommen dort meist ein Captcha. LootPanel löst keine Captchas |
| 1.0.0 | Punkte-Miner von [mpforce1](https://github.com/mpforce1/Twitch-Channel-Points-Miner) | Das Original findet seit Juli 2026 keine Drops mehr |
| 1.0.0 | Kick-Bots laufen nur, solange es Drops gibt | Spart Speicher |

## Später vielleicht

| Was | Was dagegen spricht oder fehlt |
|---|---|
| Steam-Punkteshop: Gratis-Sticker und Avatare ([FreePointsShop](https://github.com/JackieWaltRyan/FreePointsShop)) | Erst, wenn der Steam-Bot sich bewährt hat. Ein Plugin muss zur Version von ArchiSteamFarm passen |
| Alarm, wenn der ganze Server aus ist ([Healthchecks](https://healthchecks.io)) | Braucht ein Konto bei einem fremden Dienst |
| Kick-Kampagnen mit Belohnungen und Enddatum | Die Schnittstelle ist nicht dokumentiert, die Einheit der nötigen Zeit nicht bestätigt |
| Wochenübersicht aufs Handy oder bei Discord | Nichts, `LeaderboardServiceImpl.loot` kann die Zahlen schon |
| Wert der abgeholten Spiele | Braucht eine Tabelle und langsame Abfragen im Hintergrund, nicht jedes Spiel gibt es bei Steam |
| SHiFT-Codes für Borderlands ([AutoSHiFt](https://github.com/zarmstrong/autoshift)) | Das Panel müsste ein Passwort speichern |
| Nachricht bei neuem Epic-Spiel | Nur mit eigenem Schalter, sonst doppelt für alle mit Games Claimer |
| Drops des Bots „Twitch nur Drops“ melden | Seine Liste kann nur der Wächter lesen, das braucht einen eigenen, langsameren Takt |

## Nicht eingebaut

| Was | Warum |
|---|---|
| Tauschen, Marktplatz und Level-Aufstieg bei Steam | Bewegt Dinge von Wert, ein Fehler wäre nicht rückgängig zu machen |
| Automatischer Check-in bei HoYoLAB | Lohnt nur für wenige Spiele wie Genshin Impact, und Nutzer müssten ein Login-Cookie hergeben, das Zugriff auf das Spielkonto gibt |
| Drops-Kalender von ttv-alerts.com | Die Bedingungen verbieten die Weitergabe der Liste |
| Angebote von CheapShark | Macht aus einem Panel für Gratis-Beute eine Einkaufsseite |
| Eigener Discord-Bot für Gratisspiele | Games Claimer, Epic-Hinweis und GamerPower-Liste decken das ab |
| Dienste, die Captchas lösen, oder Tarnung vor Bot-Erkennung | Gefährdet die Konten der Nutzer |
