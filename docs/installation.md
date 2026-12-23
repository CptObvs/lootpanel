[← LootPanel](../README.md)

# Installation im Detail

Der normale Weg mit Docker Compose steht in der [README](../README.md#installation).

- [Mit Script](#mit-script)
- [Eigener Webserver](#eigener-webserver)
- [Neben AMP](#neben-amp)
- [Umstieg von der Python-Version](#umstieg-von-der-python-version)

## Mit Script

Für Debian und Ubuntu mit systemd. Das Script installiert bei Bedarf Docker, legt die `.env` an, startet dieselbe `compose.yaml` und schaltet den Update-Knopf im Admin-Bereich frei:

```bash
curl -fsSL https://raw.githubusercontent.com/CptObvs/lootpanel/main/install.sh | sudo bash
```

## Eigener Webserver

In der `.env` einen anderen Port eintragen: `SITE_ADDRESS=:8080`. Der vorhandene Webserver kümmert sich um HTTPS und leitet alles an diesen Port weiter. WebSockets müssen erlaubt und das Puffern abgeschaltet sein, sonst bleiben Miner-Oberflächen, Konsole und Live-Anzeige stehen.

**Apache** (ab 2.4.47, vorher `sudo a2enmod proxy proxy_http headers`), im `<VirtualHost *:443>`:

```apache
ProxyPreserveHost On
RequestHeader set X-Forwarded-Proto https
ProxyPass / http://127.0.0.1:8080/ upgrade=websocket flushpackets=on
```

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

## Neben AMP

AMP erkennt den Server unter anderem an seiner Netzwerkkarte. Docker legt für jeden Container eine neue mit zufälliger MAC-Adresse an, und AMP meldet dann `NoMatchingMachineId`. Diese drei systemd-Dateien aus [`amp`](../amp) geben Docker ein eigenes Netz. Der Server sieht danach nur noch eine Karte, die immer gleich bleibt (`lp0`).

LootPanel zuerst normal installieren, dann einmalig:

```bash
cd /opt/lootpanel
sudo install -Dm644 amp/docker-network.service -t /etc/systemd/system
sudo install -Dm644 amp/containerd.conf -t /etc/systemd/system/containerd.service.d
sudo install -Dm644 amp/docker.conf -t /etc/systemd/system/docker.service.d
sudo systemctl enable docker-network
sudo reboot
```

Nach dem Neustart AMP installieren oder die Lizenz neu aktivieren: `sudo -u amp ampinstmgr reactivateall`.

- LootPanel ist über die Ports 80 und 443 erreichbar. AMP darf sie nicht belegen, also dort kein HTTPS einrichten lassen. Ein anderer Port aus `SITE_ADDRESS` gehört auch in `docker-network.service`.
- Das gilt für alles, was auf dem Server mit Docker läuft. AMP sollte seine Spiele deshalb nicht in Docker starten.
- Die Domain braucht einen A-Eintrag, aber keinen für IPv6 (AAAA).
- In `/etc/resolv.conf` muss ein DNS-Server stehen, der nicht auf dem Server selbst läuft (nicht `127.…`).

Rückgängig machen: `sudo systemctl disable docker-network`, die drei Dateien löschen und den Server neu starten.

## Umstieg von der Python-Version

Version 3 ist in Kotlin neu geschrieben und speichert in PostgreSQL. Beim ersten Start übernimmt sie **nur die Nutzer** mit Passwort, Rolle und Einladungslimit. Bots, Einladungscodes und Sperren werden neu angelegt.

- **Zuerst den Ordner `data` und die `.env` sichern.**
- Die Container der alten Bots werden entfernt. Ihre Ordner bleiben, bis jemand im Admin-Bereich unter „Server“ aufräumt.
- Die alte Datenbank bleibt als `data/app.db.imported` liegen.
- Backend und Weboberfläche passen nur zusammen in derselben Version. `install.sh` aktualisiert beide.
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
sudo nano /opt/lootpanel/.env                   # die zwei Zeilen unten eintragen oder ändern

# 3. Installieren
sudo /opt/lootpanel/install.sh
```

```bash
SITE_ADDRESS=:8080
DATA_DIR=/opt/lootpanel/data
```

`SITE_ADDRESS` ist die Domain oder, hinter einem [eigenen Webserver](#eigener-webserver), ein freier Port. Lag die Datenbank woanders (`DATABASE_URL` in der alten `.env`), gehört sie nach `data/app.db`.
