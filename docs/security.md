[← LootPanel](../README.md)

# Security and data

**Only invite people you trust.** The browser of a bot reaches everything the server reaches, for example devices at home.

## Protection

**Docker**

- Only a small guard has access to Docker, because that means full control of the server. It has no network, accepts only a few tasks for the bots, and decides rights, user and network itself. So even somebody who takes over the backend cannot start other containers or open other folders.
- Only the guard writes to the folders of the bots.

**Bots**

- Every bot has its own network and cannot reach the others. Memory and processes are limited.
- Besides the guard, only two things run as root. `setup` gives old files to user 10001 at each start, without a network. The Twitch Drops bot is root in its container, because its login does not work otherwise. It only gets five capabilities and no way to more.
- The web pages of the bots have their own port (`BOT_UI_PORT`). For browsers, this is another website, so their scripts cannot read the login of the panel.
- Only the owner can open the web page of a bot, not even admins can.

**Accounts**

- Without an invitation, somebody can only ask for access. An admin decides. Each network can send ten requests a day.
- Whoever changes the password, is blocked or loses the bot is also logged out of its web page, after 20 seconds at most.
- Five unknown addresses of the API within a minute ban an IP address for an hour. Change it with `IP_BAN_*`.
- The database is only reachable from the server itself.

## Data

| What | Where and how long |
|---|---|
| Users, bots, loot, points, coins and games | In the database |
| Chat messages, and open requests for access or a password | In the database, 30 days |
| Logins of Twitch, Kick, Steam and the stores | In the folder of the bot. The one of Steam is encrypted. |
| Kick tokens, Discord webhooks and keys in the shop | Readable in the database and its backups |
| Logins of Epic, GOG and Steam for free games | Encrypted in the database. “Disconnect” deletes them. |
| Passwords for LootPanel | Only as hashes |
| Passwords for Twitch, Kick, Steam and the stores | Never stored by LootPanel |
| IP addresses of visitors | Only in memory, up to 1,000 |
| Output of a bot | Up to 5 MB, until its next start (`MINER_LOG_MAX_MB`) |

All users see the name, level and loot of the others, but not their bots. Everyone can hide from the leaderboard in the settings.

**Who LootPanel talks to by itself,** without data about users unless noted:

- GitHub and the registries of the images, for updates. `UPDATE_CHECK_CRON=-` turns this off.
- Epic, GOG, Steam and GamerPower, for free games, covers and which games can be played together. At Epic, the country of a connected account is sent, too.
- Twitch and Kick, for live streams, rewards and drops.
- ipwho.is, for the countries of visitors. It gets their IP addresses, so it is off until you turn it on in the rules.
- Discord and the push services of the browsers, for notifications that users have turned on.
