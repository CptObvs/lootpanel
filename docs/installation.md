[← LootPanel](../README.md)

# Special installations

The usual way is in the [README](../README.md#install). This page is only for the following cases:

- [Own web server](#own-web-server): something else already uses ports 80 and 443
- [Public landing page](#public-landing-page): strangers may ask for access
- [Separate network for Docker](#separate-network-for-docker): a program on the server is disturbed by Docker's network cards
- [A user that owns the files](#a-user-that-owns-the-files): you do not want to use `sudo` for them

## Own web server

Set these lines in `.env`:

```bash
SITE_ADDRESS=:8080
BOT_UI_PORT=8443
```

Your web server takes care of HTTPS and forwards **both** ports, 443 and 8443, to `127.0.0.1:8080`.

- Open port 8443 in the firewall, too.
- Keep the `Host` header including its port. LootPanel uses it to tell the panel from the web pages of the bots.
- Allow WebSockets and turn buffering off. Otherwise the console and the live view stand still.
- If the web server does not run on `127.0.0.1`, set its address as `TRUSTED_PROXIES` in `.env`. Otherwise all visitors share one address, and a ban affects all of them.

**Apache** 2.4.47 or newer. Run `sudo a2enmod proxy proxy_http headers`, then add to `<VirtualHost *:443>`:

```apache
ProxyPreserveHost On
RequestHeader set X-Forwarded-Proto https
ProxyPass / http://127.0.0.1:8080/ upgrade=websocket flushpackets=on
```

Add `Listen 8443` and a second `<VirtualHost *:8443>` with the same name, certificate and lines.

**Nginx**: add `listen 8443 ssl;` to the `server` block of port 443, and this:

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

## Public landing page

Strangers usually see only the login, and search engines are told to stay away. With your address in `.env`, without a `/` at the end, LootPanel introduces itself in English and at `/de` in German, and Google may list these two pages:

```bash
PUBLIC_URL=https://panel.example.com
```

- **Legal notice and privacy policy are up to you.** Put them as `impressum.html` and `datenschutz.html` into the folder `legal` next to `compose.yaml`. Without the files, the links on the page lead nowhere.
- **Tell Google about the page.** Add your address in the [Search Console](https://search.google.com/search-console) and enter `sitemap.xml` under “Sitemaps”. Until the page is listed, days or weeks can pass.
- **Check every request for access yourself** and do not publish an invitation code, because [bots reach everything the server reaches](security.md).

If you installed LootPanel before 1.6.0, get the new `compose.yaml` first, see [updates](operation.md#updates).

## Separate network for Docker

Docker adds a network card with a random MAC address for each container. Programs that tie their licence to the network cards then take the server for another one. With a network of its own, Docker only shows one card that never changes (`lp0`). You need your own web server for this.

> [!WARNING]
> This affects everything that runs in Docker on this server: ports of other containers are no longer reachable from outside. The script also replaces an existing `docker-network.service` and stops the server from forwarding other traffic (`FORWARD DROP`).

1. Install LootPanel as usual.
2. Make sure that `/etc/resolv.conf` contains a DNS server that does not run on this server (not `127.…`).
3. In the folder of LootPanel, set up the network. The script also changes `SITE_ADDRESS` and `TRUSTED_PROXIES` in `.env`:

   ```bash
   sudo git clone --depth 1 https://github.com/CptObvs/lootpanel.git /tmp/lootpanel
   sudo cp -r /tmp/lootpanel/docker-network .
   sudo ./docker-network/setup.sh
   sudo reboot
   ```

4. Afterwards, in the same folder: `sudo docker compose up -d`
5. Set up [your web server](#own-web-server) for both ports, but with `http://10.213.77.2:8090/` as the target. Only the server itself reaches this address.

To undo it, run `sudo ./docker-network/setup.sh --undo`, change `SITE_ADDRESS` and `TRUSTED_PROXIES` in `.env` and restart the server.

## A user that owns the files

LootPanel and its bots run as user 10001. A user with this number on the server can read and change their files without `sudo`:

```bash
sudo useradd --create-home --uid 10001 --shell /bin/bash lootpanel
```

- **Do not add this user to the group `docker`.** Whoever controls Docker is practically root. Keep running `docker compose` with `sudo`.
- To change the number of an existing user, stop LootPanel and the programs of that user first. Then run `sudo groupmod -g 10001 NAME && sudo usermod -u 10001 -g 10001 NAME`, and hand over files outside the home folder with `chown`.
- The folders of Twitch Drops bots belong to root, otherwise their login does not work.
