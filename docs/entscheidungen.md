# Entscheidungen

Was für LootPanel überlegt wurde und warum es drin ist oder nicht. Neue Entscheidungen kommen oben in ihre Tabelle. Bevor du etwas aus „Nicht eingebaut“ vorschlägst, lies den Grund: Oft gilt er noch.

Wie einzelne Änderungen gebaut sind, steht in den `design.md` unter [`openspec/changes/archive`](../openspec/changes/archive).

## Eingebaut

| Seit | Was | Warum |
|---|---|---|
| 1.3.0 | Duelle in Zügen statt live | Freunde sind selten gleichzeitig online. Der Server hält das Spielfeld, im Browser kommt nur an, was man sehen darf |
| 1.3.0 | Höchstens 30 XP am Tag aus Minispielen, pro Spiel und Gegner nur einmal | Sonst lohnt sich ein Zweit-Account mehr als die Bots |
| 1.3.0 | Der Steam-Bot holt Gratisspiele und DLCs über `addlicense` | Geht ohne Browser und ohne Captcha. Anfangs aus, weil es die Bibliothek verändert. Höchstens ein Versuch pro Prüfung |
| 1.3.0 | Der Games Claimer schreibt nicht mehr selbst an Discord | LootPanel meldet dasselbe schon, per Push und Discord. Vorher kam es doppelt |
| 1.3.0 | Push wird einmal pro Browser angeboten | Der Schalter war zu versteckt. Wer ablehnt, wird nicht wieder gefragt |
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
| Steam-Punkteshop: Gratis-Sticker und Avatare ([FreePointsShop](https://github.com/DevSplash/FreePointsShop)) | Erst, wenn der Steam-Bot sich bewährt hat. Ein Plugin muss zur Version von ArchiSteamFarm passen |
| Alarm, wenn der ganze Server aus ist ([Healthchecks](https://healthchecks.io)) | Braucht ein Konto bei einem fremden Dienst |
| Kick-Kampagnen mit Belohnungen und Enddatum | Die Schnittstelle ist nicht dokumentiert, die Einheit der nötigen Zeit nicht bestätigt |
| Wochenübersicht aufs Handy oder bei Discord | Nichts, `LeaderboardServiceImpl.loot` kann die Zahlen schon |
| Wert der abgeholten Spiele | Braucht eine Tabelle und langsame Abfragen im Hintergrund, nicht jedes Spiel gibt es bei Steam |
| SHiFT-Codes für Borderlands ([AutoSHiFt](https://github.com/zarmstrong/autoshift)) | Das Panel müsste ein Passwort speichern |
| Nachricht bei neuem Epic-Spiel | Nur mit eigenem Schalter, sonst doppelt für alle mit Games Claimer |
| Drops des Bots „Twitch nur Drops“ melden | Seine Liste kann nur der Wächter lesen, das braucht einen eigenen, langsameren Takt |

| Games Claimer nur starten, wenn er sucht | Spart etwa 1 GB pro Bot. Vorher mit echten Logins prüfen, ob sie den Neustart überstehen |
| Saisons, gemeinsames Wochenziel und Titel in der Community | Erst sehen, ob die Minispiele genutzt werden |

## Nicht eingebaut

| Was | Warum |
|---|---|
| Einen der Bots selbst nachbauen | Ihr Wert ist, dass jemand sie fast jede Woche an geänderte Webseiten anpasst. Der Kick-Miner müsste außerdem einen Browser nachahmen. Beides könnten wir nicht besser. LootPanel macht deshalb nur selbst, was über offene Schnittstellen geht |
| Eigene Abspaltung des Games Claimers | 18 Versionen in fünf Monaten: Wir kämen mit dem Übernehmen nicht nach. Fehler besser dort melden |
| Plugins für Gratis-Pakete bei Steam ([FreePackages](https://github.com/Citrinate/FreePackages), [ASFFreeGames](https://github.com/maxisoft/ASFFreeGames)) | Das eine flutet die Bibliothek, das andere liest Reddit und ist seit März 2025 ohne neue Version. Der eingebaute Befehl reicht |
| Discord Quests | Discord verbietet automatisierte Nutzerkonten, 2026 wurden Konten dafür gesperrt |
| Microsoft Rewards | Bots sind verboten, und am selben Konto hängen oft Mails und Xbox-Käufe |
| Drops bei YouTube und Rumble | Kein gepflegter Bot. Für YouTube müsste ein Google-Konto auf dem Server eingeloggt sein |
| Trovo | Hat das Ende seiner Streams für Juni 2026 angekündigt |
| Eigener Bot für itch.io ([ItchClaim](https://github.com/Smart123s/ItchClaim)) | Braucht das Passwort und umgeht Cloudflare. itch.io kann schon der Games Claimer |
| Drops bei Bilibili | Nur für chinesische Spielkonten |
| [GrubDrops](https://github.com/grubdrops/grubdrops) für Twitch und Kick | Kann nichts Neues und will Zugriff auf Docker |
| Stores von PlayStation und Xbox | Im Konto liegen Zahlungsdaten. Den Microsoft Store kann der Games Claimer |
| Tauschen, Marktplatz und Level-Aufstieg bei Steam | Bewegt Dinge von Wert, ein Fehler wäre nicht rückgängig zu machen |
| Automatischer Check-in bei HoYoLAB | Lohnt nur für wenige Spiele wie Genshin Impact, und Nutzer müssten ein Login-Cookie hergeben, das Zugriff auf das Spielkonto gibt |
| Drops-Kalender von ttv-alerts.com | Die Bedingungen verbieten die Weitergabe der Liste |
| Angebote von CheapShark | Macht aus einem Panel für Gratis-Beute eine Einkaufsseite |
| Eigener Discord-Bot für Gratisspiele | Games Claimer, Epic-Hinweis und GamerPower-Liste decken das ab |
| Dienste, die Captchas lösen, oder Tarnung vor Bot-Erkennung | Gefährdet die Konten der Nutzer |
