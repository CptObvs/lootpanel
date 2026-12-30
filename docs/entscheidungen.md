# Entscheidungen

Was für LootPanel überlegt wurde und warum es drin ist oder nicht. Neue Entscheidungen kommen oben in ihre Tabelle. Bevor du etwas aus „Nicht eingebaut“ vorschlägst, lies den Grund: Oft gilt er noch.

Wie einzelne Änderungen gebaut sind, steht in den `design.md` unter [`openspec/changes/archive`](../openspec/changes/archive).

## Eingebaut

| Seit | Was | Warum |
|---|---|---|
| 1.5.0 | Roulette an einem gemeinsamen Tisch | Alle sehen, wer was setzt. Der erste Einsatz startet eine Minute, danach dreht das Rad von selbst. Es dreht früher, sobald alle bereit sind, allein also sofort. Namen sieht man am Tisch auch von Nutzern, die in der Rangliste versteckt sind: Wer mitspielt, sitzt sichtbar da |
| 1.5.0 | Vorteile im Shop: Streak-Schild, Goldader, Megafon, Namensfarben | Coins sollen auch ohne Keys etwas wert sein. Zusätzliche Bots, Einladungen und XP gibt es nicht zu kaufen: Das eine belastet den Server, das andere umgeht den Admin, das letzte macht die Rangliste käuflich |
| 1.5.0 | Codes aus der eigenen Beute ohne Freigabe in den Shop | Der Code kommt nachweislich vom Bot, prüfen muss ihn niemand. Jeder entscheidet einzeln und legt den Preis fest, auch 0. Selbst eingetippte Keys brauchen weiter die Freigabe |
| 1.5.0 | Admins können Coins schenken | So kann jeder gleich mitspielen. Steht im Protokoll der Admins und im Verlauf des Nutzers |
| 1.5.0 | Epic nie mehr im Browser des Bots | Von dort kamen fast alle Captchas. Ohne verbundenes Konto lässt der Bot Epic aus und bittet um den Login |
| 1.5.0 | Zur Auswahl stehen nur Epic, Prime Gaming, GOG und Steam | Diese vier funktionieren verlässlich. Wer schon einen anderen Store gewählt hat, behält ihn |
| 1.5.0 | Bots heißen in der Auswahl nach dem, was sie tun: „Du wählst die Streamer“ oder „Sucht Streamer selbst“ | „Nur Drops“ führte in die Irre, denn dieser Bot sammelt nebenbei auch Punkte |
| 1.5.0 | „Gerade gratis“ nur noch beim Games Claimer | Auf der Übersicht der Bots lenkte es ab |
| 1.5.0 | Bei Epic nur noch einloggen und bestätigen, keine Adresse mehr einfügen | Epic hat dafür einen Login mit Code, wie bei Spielkonsolen. Der Launcher darf ihn nicht nutzen, deshalb beginnt LootPanel ihn mit der Kennung von Fortnite auf der Switch und wechselt danach zum Launcher. Epic nennt beim Bestätigen deshalb vielleicht „Fortnite“. Gibt Epic eines Tages keinen Code mehr heraus, kommt von allein wieder das Einfügen |
| 1.5.0 | Bei GOG bleibt das Einfügen, verbindet aber sofort | GOG hat keinen Login mit Code. Die Adresse automatisch abzufangen ginge nur mit einer Browser-Erweiterung, die jeder installieren müsste |
| 1.5.0 | Eigener Abholer auch für GOG, gemeinsamer Unterbau für alle Stores | GOGs Webseite holt Geschenke mit einem Login ab, wie ihn auch GOG Galaxy bekommt. Ein neuer Store ist jetzt eine Klasse, die `OwnStore` umsetzt. Ob GOG den Login von Galaxy dafür annimmt, zeigt erst ein echtes Konto. Wenn nicht, bekommt der Nutzer den Link |
| 1.5.0 | Ein Bot für alle Stores statt eigener Zeilen für Epic und GOG | Wer den Bot startet, erwartet, dass er alles abholt. Die Konten bei Epic und GOG gehören deshalb zum Games Claimer: ein Schalter, eine Login-Seite, eine Liste. Dort arbeitet LootPanel selbst, bei den anderen Stores der Browser des Bots. Ist der Bot aus, wird nichts abgeholt |
| 1.5.0 | Der Container läuft auch, wenn kein Store den Browser braucht | Er wartet dann nur und braucht fast keinen Speicher. So starten, stoppen und enden alle Bots gleich |
| 1.5.0 | GOG nur noch im eigenen Browser neu einloggen | Wer im Browser des Bots schon eingeloggt ist, kann es bleiben. Captchas gab es dort bisher nicht |
| 1.5.0 | 100-%-Rabatte bei Epic nur auf Wunsch, Handyspiele von Anfang an | Handyspiele holte der Games Claimer schon immer. Die Rabatte sind meist kleine Spiele, die nicht jeder in der Bibliothek will. Klappt eins nicht, kommt keine Nachricht |
| 1.5.0 | Schatzgrube mit eigenem Gold statt Coins | Ein Spiel zum Klicken würde den Shop sonst entwerten. Jede Truhe bringt einen Coin, höchstens 20 am Tag. Der Server rechnet, der Browser zeigt Schläge nur früher an |
| 1.4.0 | Eigener Abholer für Epic statt eines Bots | Epic fragt im Browser der Bots fast immer nach einem Captcha und lehnt die Lösung oft ab. LootPanel nimmt deshalb die Schnittstelle von Epics Launcher: kein Browser, kein Container, kein Passwort. Epic sieht das nicht vor, deshalb nur mit bestätigtem Hinweis. Verlangt Epic ein Captcha, bekommt der Nutzer den Link. Seit 1.5.0 Teil des Games Claimers |
| 1.4.0 | Warum Epic und nicht Twitch oder Kick | Twitch verlangt einen Nachweis aus dem Browser, Kick prüft, ob ein echter Browser anfragt. Beides ginge nur mit Tarnung |
| 1.4.0 | Punkte-Bots laufen auf Wunsch nur, wenn jemand live ist | Spart Speicher. Eine Abfrage für alle Bots alle zwei Minuten, ohne Login. Zehn Minuten Nachlauf, weil Streams oft kurz abreißen |
| 1.4.0 | Coins für laufende Bots, doppelt für sparsame, bezahlt für höchstens fünf | Wer Speicher spart, soll mehr davon haben. Ohne Grenze lohnte es sich, nutzlose Bots laufen zu lassen |
| 1.4.0 | Coins lassen sich weder kaufen noch auszahlen | Sonst wäre das Casino Glücksspiel. Einsatz höchstens 500 Coins, vor dem ersten Spiel ein Hinweis |
| 1.4.0 | Keys im Shop, auch von Nutzern, aber erst nach Freigabe | So bekommt ein übriger Key einen neuen Besitzer. Ob ein Key geht, kann LootPanel nicht prüfen, Admins können Käufe erstatten |
| 1.4.0 | Roulette und Blackjack statt weiterer Minispiele | So gewünscht. Der Server zieht die Zahlen und Karten |
| 1.4.0 | Coins zum Start nur für Nutzer, die es schon gab | Sonst lohnt es sich, mit Einladungen neue Konten anzulegen |
| 1.3.0 | Das Schloss des Tages bringt einmal am Tag 10 XP | Sonst lohnt sich ein Zweit-Account mehr als die Bots |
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
| Coins an andere verschenken | Mit Zweit-Accounts ließe sich die Grenze für Bots umgehen |
| Alarm, wenn der ganze Server aus ist ([Healthchecks](https://healthchecks.io)) | Braucht ein Konto bei einem fremden Dienst |
| Kick-Kampagnen mit Belohnungen und Enddatum | Die Schnittstelle ist nicht dokumentiert, die Einheit der nötigen Zeit nicht bestätigt |
| Wochenübersicht aufs Handy oder bei Discord | Nichts, `LeaderboardServiceImpl.loot` kann die Zahlen schon |
| Wert der abgeholten Spiele | Braucht eine Tabelle und langsame Abfragen im Hintergrund, nicht jedes Spiel gibt es bei Steam |
| SHiFT-Codes für Borderlands ([AutoSHiFt](https://github.com/zarmstrong/autoshift)) | Das Panel müsste ein Passwort speichern |
| Nachricht bei neuem Epic-Spiel | Nur mit eigenem Schalter, sonst doppelt für alle mit Games Claimer |
| Drops des Bots „Twitch nur Drops“ melden | Seine Liste kann nur der Wächter lesen, das braucht einen eigenen, langsameren Takt |

| Games Claimer nur starten, wenn er sucht | Spart etwa 1 GB pro Bot. Vorher mit echten Logins prüfen, ob sie den Neustart überstehen |
| Duelle (Schatzsuche und Bot-Raubzug) | Gab es in 1.3.0, seit 1.4.0 wieder weg, so gewünscht. Roulette, Blackjack und das Schloss des Tages reichen |
| Saisons, gemeinsames Wochenziel und Titel in der Community | Erst sehen, ob die Minispiele genutzt werden |

## Nicht eingebaut

| Was | Warum |
|---|---|
| Die übrigen Bots selbst nachbauen | Ihr Wert ist, dass jemand sie fast jede Woche an geänderte Webseiten anpasst. Der Kick-Miner müsste außerdem einen Browser nachahmen. Beides könnten wir nicht besser. LootPanel macht deshalb nur selbst, was ohne Browser geht, bisher Epic und GOG |
| Eigener Abholer für Prime Gaming | Die Liste geht ohne Login, das Abholen nur mit den Cookies von Amazon. Ob der Login des Spiele-Launchers reicht, hat noch niemand gezeigt, und am Konto hängen Einkäufe. Der Games Claimer kann es |
| Eigener Abholer für Steam | Kann der Steam-Bot schon ohne Browser |
| Eigener Abholer für itch.io, IndieGala, Ubisoft und Microsoft | Kein Login, den LootPanel nutzen könnte: itch.io hat seinen Login mit Code für die eigene App abgeschaltet, IndieGala verlangt das Passwort. Sonst ginge es nur mit kopierten Cookies oder am Schutz vor Bots vorbei |
| Gratis-Assets bei Fab | Laufen über Epics Kasse mit Captcha, und vorher muss jeder selbst die Lizenz annehmen |
| Bedingungen von Stores automatisch annehmen | Das ist ein Vertrag, den schließt der Nutzer selbst |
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
