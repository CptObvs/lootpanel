[← LootPanel](../README.de.md)

# Installation im Detail

Der normale Weg mit Docker Compose steht in der [README](../README.de.md#installation).

- [Eigener Webserver](#eigener-webserver)
- [Öffentliche Startseite](#öffentliche-startseite)
- [Eigenes Netz für Docker](#eigenes-netz-für-docker)
- [Eigener Nutzer auf dem Server](#eigener-nutzer-auf-dem-server)

## Eigener Webserver

In der `.env` einen anderen Port für LootPanel und den öffentlichen Port für die Oberflächen der Bots eintragen:

```bash
SITE_ADDRESS=:8080
BOT_UI_PORT=8443
```

Der vorhandene Webserver kümmert sich um HTTPS und leitet **beide** Adressen an `:8080` weiter, die normale (443) und die mit dem Port 8443. Der zweite Port muss auch in der Firewall offen sein. LootPanel erkennt am `Host`-Header, welche gemeint ist, deshalb muss der Port darin stehen bleiben. WebSockets müssen erlaubt und das Puffern abgeschaltet sein, sonst bleiben Miner-Oberflächen, Konsole und Live-Anzeige stehen.

**Apache** (ab 2.4.47, vorher `sudo a2enmod proxy proxy_http headers`), im `<VirtualHost *:443>`:

```apache
ProxyPreserveHost On
RequestHeader set X-Forwarded-Proto https
ProxyPass / http://127.0.0.1:8080/ upgrade=websocket flushpackets=on
```

Dazu `Listen 8443` und ein zweiter `<VirtualHost *:8443>` mit demselben Namen, demselben Zertifikat und denselben drei Zeilen.

Läuft der Webserver nicht auf `127.0.0.1`, gehört seine Adresse als `TRUSTED_PROXIES` in die `.env`. Sonst haben für LootPanel alle Besucher dieselbe Adresse, und eine Sperre trifft alle.

**Nginx**, im `server`-Block für Port 443, der dazu `listen 8443 ssl;` bekommt:

```nginx
location / {
    proxy_pass http://127.0.0.1:8080;
    proxy_http_version 1.1;
    proxy_buffering off;
    proxy_set_header Host $http_host;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    proxy_set_header X-Forwarded-Proto $scheme;
    proxy_set_header Upgrade $http_upgrade;
    proxy_set_header Connection "upgrade";
}
```

## Öffentliche Startseite

Standardmäßig sehen Fremde nur den Login, und Suchmaschinen lassen LootPanel aus. Mit der eigenen Adresse in der `.env`, ohne `/` am Ende, stellt sich LootPanel unter `/` (Englisch) und `/de` vor, und Google darf diese beiden Seiten finden:

```bash
PUBLIC_URL=https://panel.example.com
```

Wer LootPanel vor 1.6.0 installiert hat, lädt vorher die neue `compose.yaml`, wie unter [Updates](betrieb.md#updates) beschrieben. Mit der alten passiert nichts.

Dort können Fremde einen Zugang anfragen. Wer eingeloggt ist, landet weiter direkt bei seinen Bots.

- **Impressum und Datenschutzerklärung sind deine Aufgabe.** LootPanel verlinkt sie nur. Lege sie als `impressum.html` und `datenschutz.html` in den Ordner `legal` neben der `compose.yaml`. Fehlt eine Datei, führt ihr Link ins Leere (404).
- **Fremde nur über die Freischaltung hereinlassen**, nicht mit einem öffentlichen Einladungscode. Ein Admin sollte jede Anfrage prüfen: Die Bots erreichen alles, was der Server erreicht, siehe [Sicherheit](sicherheit.md).

## Eigenes Netz für Docker

Docker legt für jeden Container eine Netzwerkkarte mit zufälliger MAC-Adresse an. Programme, die ihre Lizenz an die Netzwerkkarten binden, halten den Server dann für einen anderen. Mit einem eigenen Netz für Docker sieht der Server nur noch eine Karte, die immer gleich bleibt (`lp0`). Ein vorhandener Webserver behält die Ports 80 und 443 und reicht LootPanel weiter.

Dafür braucht es neben der `compose.yaml` den Ordner [`docker-network`](../docker-network), den es nur im Repo gibt. LootPanel zuerst normal installieren, dann einmalig in dessen Ordner:

```bash
sudo git clone --depth 1 https://github.com/CptObvs/lootpanel.git /tmp/lootpanel
sudo cp -r /tmp/lootpanel/docker-network .     # beides entfällt, wenn der Ordner schon da ist
sudo ./docker-network/setup.sh     # trägt auch SITE_ADDRESS, TRUSTED_PROXIES und BOT_UI_PORT in die .env ein
sudo reboot
sudo docker compose up -d          # danach, wieder im Ordner von LootPanel
```

| Adresse | Was |
|---|---|
| `10.213.77.1` | der Server, steht als `TRUSTED_PROXIES` in der `.env` |
| `10.213.77.2:8090` | LootPanel, nur vom Server selbst aus erreichbar |

Im `<VirtualHost *:443>` von Apache und genauso in einem zweiten für den Port 8443 (Module und `Listen` wie unter [Eigener Webserver](#eigener-webserver)):

```apache
ProxyPreserveHost On
RequestHeader set X-Forwarded-Proto https
ProxyPass / http://10.213.77.2:8090/ upgrade=websocket flushpackets=on
```

- Das eigene Netz gilt für alles, was auf dem Server mit Docker läuft. Ports anderer Container sind von außen nicht mehr erreichbar.
- In `/etc/resolv.conf` muss ein DNS-Server stehen, der nicht auf dem Server selbst läuft (nicht `127.…`).
- Das Script überschreibt eine vorhandene `docker-network.service` und stellt `iptables` so ein, dass der Server sonst nichts weiterleitet (`FORWARD DROP`).

Rückgängig machen: `sudo ./docker-network/setup.sh --undo`, die `.env` anpassen und den Server neu starten.

## Eigener Nutzer auf dem Server

Backend, Weboberfläche und Bots laufen als Nutzer 10001. Hat ein Nutzer auf dem Server genau diese Nummer, gehören ihm alle Dateien und er kann sie ohne `sudo` lesen und ändern:

```bash
sudo useradd --create-home --uid 10001 --shell /bin/bash tooling
sudo -u tooling git clone https://github.com/CptObvs/lootpanel.git /home/tooling/lootpanel
```

- Hat ein vorhandener Nutzer eine andere Nummer, vorher LootPanel und seine Programme stoppen, dann `sudo groupmod -g 10001 tooling && sudo usermod -u 10001 -g 10001 tooling`. Dateien außerhalb seines Home-Ordners danach mit `chown` übergeben.
- In die Gruppe `docker` gehört er nicht: Wer Docker steuert, ist praktisch root. Container startet nur der Wächter, `docker compose` läuft mit `sudo`.
- Die Ordner der Drops-Miner gehören root, sonst startet deren Login-Browser nicht.
