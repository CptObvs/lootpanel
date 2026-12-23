[← LootPanel](../README.md)

# Installation im Detail

Der normale Weg mit Docker Compose steht in der [README](../README.md#installation).

- [Eigener Webserver](#eigener-webserver)
- [Eigenes Netz für Docker](#eigenes-netz-für-docker)
- [Umstieg von einer Installation mit `install.sh`](#umstieg-von-einer-installation-mit-installsh)
- [Umstieg von der Python-Version](#umstieg-von-der-python-version)

## Eigener Webserver

In der `.env` einen anderen Port eintragen: `SITE_ADDRESS=:8080`. Der vorhandene Webserver kümmert sich um HTTPS und leitet alles an diesen Port weiter. WebSockets müssen erlaubt und das Puffern abgeschaltet sein, sonst bleiben Miner-Oberflächen, Konsole und Live-Anzeige stehen.

**Apache** (ab 2.4.47, vorher `sudo a2enmod proxy proxy_http headers`), im `<VirtualHost *:443>`:

```apache
ProxyPreserveHost On
RequestHeader set X-Forwarded-Proto https
ProxyPass / http://127.0.0.1:8080/ upgrade=websocket flushpackets=on
```

Läuft der Webserver nicht auf `127.0.0.1`, gehört seine Adresse als `TRUSTED_PROXIES` in die `.env`. Sonst haben für LootPanel alle Besucher dieselbe Adresse, und eine Sperre trifft alle.

**Nginx**, im `server`-Block für Port 443:

```nginx
location / {
    proxy_pass http://127.0.0.1:8080;
    proxy_http_version 1.1;
    proxy_buffering off;
    proxy_set_header Host $host;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    proxy_set_header X-Forwarded-Proto $scheme;
    proxy_set_header Upgrade $http_upgrade;
    proxy_set_header Connection "upgrade";
}
```

## Eigenes Netz für Docker

Docker legt für jeden Container eine Netzwerkkarte mit zufälliger MAC-Adresse an. Programme, die ihre Lizenz an die Netzwerkkarten binden, halten den Server dann für einen anderen. Mit einem eigenen Netz für Docker sieht der Server nur noch eine Karte, die immer gleich bleibt (`lp0`). Ein vorhandener Webserver behält die Ports 80 und 443 und reicht LootPanel weiter.

Dafür braucht es neben der `compose.yaml` den Ordner [`docker-network`](../docker-network), am einfachsten mit `git clone`. LootPanel zuerst normal installieren, dann einmalig:

```bash
sudo ./docker-network/setup.sh     # trägt auch SITE_ADDRESS und TRUSTED_PROXIES in die .env ein
sudo reboot
sudo docker compose up -d          # danach, wieder im Ordner von LootPanel
```

| Adresse | Was |
|---|---|
| `10.213.77.1` | der Server, steht als `TRUSTED_PROXIES` in der `.env` |
| `10.213.77.2:8090` | LootPanel, nur vom Server selbst aus erreichbar |

Im `<VirtualHost *:443>` von Apache (Module wie unter [Eigener Webserver](#eigener-webserver)):

```apache
ProxyPreserveHost On
RequestHeader set X-Forwarded-Proto https
ProxyPass / http://10.213.77.2:8090/ upgrade=websocket flushpackets=on
```

- Das eigene Netz gilt für alles, was auf dem Server mit Docker läuft. Ports anderer Container sind von außen nicht mehr erreichbar.
- In `/etc/resolv.conf` muss ein DNS-Server stehen, der nicht auf dem Server selbst läuft (nicht `127.…`).
- Das Script überschreibt eine vorhandene `docker-network.service` und stellt `iptables` so ein, dass der Server sonst nichts weiterleitet (`FORWARD DROP`).

Rückgängig machen: `sudo ./docker-network/setup.sh --undo`, die `.env` anpassen und den Server neu starten.

## Umstieg von einer Installation mit `install.sh`

LootPanel wird nicht mehr auf dem Server gebaut, sondern als fertiges Image geladen. Den Update-Knopf und sein Script, das als root lief, gibt es nicht mehr. Die Daten bleiben, wo sie sind, und gehören danach nicht mehr root.

Im Ordner von LootPanel:

```bash
# Vorher im Admin-Bereich unter „Server“ ein Backup machen
sudo systemctl disable --now lootpanel-update.path
sudo rm -f /etc/systemd/system/lootpanel-update.path /etc/systemd/system/lootpanel-update.service
sudo systemctl daemon-reload

sudo git pull --ff-only
sudo docker compose pull
sudo docker compose up -d
```

Laufende Bots einmal neu starten, erst dann laufen auch sie ohne root.

## Umstieg von der Python-Version

Version 3 ist in Kotlin neu geschrieben und speichert in PostgreSQL. Beim ersten Start übernimmt sie **nur die Nutzer** mit Passwort, Rolle und Einladungslimit. Bots, Einladungscodes und Sperren werden neu angelegt.

- **Zuerst den Ordner `data` und die `.env` sichern.**
- Die Container der alten Bots werden entfernt. Ihre Ordner bleiben, bis jemand im Admin-Bereich unter „Server“ aufräumt.
- Die alte Datenbank bleibt als `data/app.db.imported` liegen.
- Backend und Weboberfläche passen nur zusammen in derselben Version. `docker compose pull` lädt beide.
- Alle müssen sich neu anmelden, wenn in `.env` noch das Beispiel-`JWT_SECRET` stand. Es ist öffentlich bekannt und wird durch ein zufälliges ersetzt.
- Alte Zeilen wie `CORS_ORIGINS`, `KEEP_MINERS_RUNNING`, `DATABASE_URL`, `MAX_INSTANCES_PER_USER`, `DOCKER_IMAGE` oder `V2_DOCKER_IMAGE` haben keine Wirkung mehr und können weg.

So ziehen die Daten in einen neuen Ordner um. Der alte bleibt unverändert als Sicherung:

```bash
# 1. Die alte Version beenden, auch den Dienst der Weboberfläche
sudo systemctl disable --now dein-dienst

# 2. Die neue Version holen und die Daten kopieren
sudo git clone https://github.com/CptObvs/lootpanel.git /opt/lootpanel
sudo cp -a /alter/ordner/data /opt/lootpanel/data
sudo cp /alter/ordner/.env /opt/lootpanel/.env
sudo nano /opt/lootpanel/.env                   # die drei Zeilen unten eintragen oder ändern

# 3. Starten
cd /opt/lootpanel && sudo docker compose up -d
```

```bash
SITE_ADDRESS=:8080
DATA_DIR=/opt/lootpanel/data
DB_PASSWORD=ein-langes-zufälliges-passwort
```

`SITE_ADDRESS` ist die Domain oder, hinter einem [eigenen Webserver](#eigener-webserver), ein freier Port. Lag die Datenbank woanders (`DATABASE_URL` in der alten `.env`), gehört sie nach `data/app.db`.
