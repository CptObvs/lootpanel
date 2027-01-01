[← LootPanel](../README.md)

# Operation

For the admin of a running installation. All commands run in `/opt/lootpanel`.

- [Updates](#updates)
- [Backups](#backups) and [moving to another server](#moving-to-another-server)
- [Forgotten password](#forgotten-password)
- [Admin area](#admin-area)
- [Bots](#bots): [Twitch](#twitch) · [Games Claimer](#games-claimer) · [Kick](#kick) · [Steam cards](#steam-cards)
- [Coins and shop](#coins-and-shop)

## Updates

```bash
sudo docker compose pull
sudo docker compose up -d
```

The bots keep running meanwhile. The [releases](https://github.com/CptObvs/lootpanel/releases) say what is new.

- **`compose.yaml` changes rarely.** Getting it again never hurts, unless you have edited it: repeat the `curl` from the [installation](../README.md#install), or run `sudo git pull --ff-only` in a cloned folder.
- **Bots:** every night at 5, LootPanel downloads new versions. A bot changes to it at its next restart, or by itself if you turn on “Update automatically” in the rules. `DOCKER_PULL_ON_START=false` keeps all versions as they are.
- **Kick and Steam bots** stay at a fixed version that fits LootPanel. Do not change `KICK_DOCKER_IMAGE` or `STEAM_DOCKER_IMAGE`, new versions come with LootPanel.
- **To stay at one version of LootPanel,** replace `latest` by the same number, like `1.8.0`, for `lootpanel` and `lootpanel-web` everywhere in `compose.yaml`. The page “Updates” then does not know what is installed, and you delete old images yourself.

## Backups

Every night at 4:30, a copy of the database goes to `data/backups`. In “Admin → Server” you can create, download and restore one.

- **Backups contain secrets:** webhooks, Kick tokens, keys from the shop and password hashes. Keep them safe.
- **They do not contain** the logins inside the bots (`data/instances`). To save everything, copy the folder `data` and the file `.env`.
- **Restoring** first saves the current state and stops all bots. Passwords, roles and blocks are then those of the backup, so repeat what you changed since. Everybody has to log in again, and you start the bots yourself.

### Moving to another server

1. On the old server, stop all bots in “Admin → Bots”. Create a backup in “Admin → Server”, then run `sudo docker compose down`.
2. Install Docker on the new server. Copy the whole folder `/opt/lootpanel` (and `DATA_DIR`, if it is elsewhere) there as root and keep the owners of the files, for example with `sudo rsync -a --numeric-ids`. The logins only work together with the key in `data/jwt-secret`.
3. Run `sudo docker compose up -d`, log in as `admin` with the new password from `data/initial-password.txt` and restore the backup.
4. Log in with your old password and start the bots.

## Forgotten password

Users ask for a new password on the login page. The request appears in “Admin → Users”. LootPanel sends nothing itself: you reset the password and pass it on. **First make sure that the address really belongs to the user,** because anyone can ask.

If you are locked out yourself:

1. Add the line `RESET_PASSWORD_FOR=admin` to `.env`, or another username.
2. Run `sudo docker compose up -d --wait`, then `sudo cat data/initial-password.txt`.
3. **Remove the line** and run `sudo docker compose up -d` again. Otherwise every start sets another password.

## Admin area

| Page | Good to know |
|---|---|
| Overview | Checks the server every morning at 6 and whenever you like |
| Bots | A bot that crashes or hangs is started again after 1, 5, 15, 60 and 180 minutes. Then it stays off and its owner gets a message. |
| Users | Approve requests, change limits, give coins |
| Shop | Add rewards, approve keys that users offer, refund purchases |
| Server | Backups, storage, visitors and the log, which also shows what admins have changed |
| Rules | Limits for everyone, for example 5 bots per user and 2 GB of memory per bot |

- **Bots stop after 30 days,** so that forgotten ones do not fill the server. Their logins stay. Owners can extend the time, and you can change it in the rules.
- **“Clean up”** puts folders of bots that no longer exist into `data/instances/.removed`, and deletes them after 30 days. If a backup brings such a bot back meanwhile, it gets its folder back. Deleting a bot, however, deletes its logins at once.

## Bots

LootPanel guides users through each bot. These are the points people ask about.

### Twitch

- **Two streams at a time:** Twitch does not count more per account, including those you watch yourself.
- **Runs but earns nothing:** if somebody is live and no point arrives for three hours, the owner gets a message. A restart often helps.
- **Drops need a link:** Twitch only gives most rewards to a linked game account. The Twitch Drops bot names chosen games that are not linked.
- **Savings goals** only tell when there are enough points. Redeeming stays with the user.
- **“Twitch does not know …”:** the name is misspelled or has changed. Create the bot again with the right one.
- **Another points miner:** forks with the same `run.py` work, too. Change `POINTS_DOCKER_IMAGE` in `.env`, apply it and restart the bots. The [original](https://github.com/rdavydov/Twitch-Channel-Points-Miner-v2) finds no drops any more.

### Games Claimer

LootPanel claims at Epic, GOG and Steam itself, every 15 minutes while the bot is on. Prime Gaming is done by the browser of the bot, once a day at 18:00 unless its owner changes that. Its container only exists for that time.

- **While a login is open, the bot claims nothing.** After 30 minutes it goes on without that store.
- **Tick “Remember me” in the store,** otherwise a login can end soon. Use the window of the right store, because each one has its own profile.
- **LootPanel never solves captchas** but asks the owner. `DOCKER_TIMEZONE` should be that of the server's internet connection, and `DOCKER_STOP_TIMEOUT` must not be below 45, because the browser saves new logins late.
- **Epic** may call LootPanel “Fortnite” when you confirm the login. That is right. **Never confirm a link that somebody sent you:** the games would go to their bot.
- **GOG** shows an empty page after the login. Its address goes into the field in LootPanel. Whoever claims there agrees to advertising by email, which can be turned off in the GOG account.
- **The stores do not provide for this.** A ban is unlikely but possible.
- **LootPanel never buys anything.** It checks the price right before claiming at Epic, only takes the giveaway of the start page at GOG, and at Steam only what the store adds for free.
- **Codes** stay in the list until they are marked as redeemed. LootPanel reminds once after three days, for Legacy Games after one.

### Kick

- **The Kick app keeps loading after the scan?** Then log in with a token.
- **Some drops need a linked game account.** Users link it once at Kick.
- **The bot sleeps while there are no drops** for its games. LootPanel looks every ten minutes.

### Steam cards

> [!WARNING]
> The [Steam Subscriber Agreement](https://store.steampowered.com/subscriber_agreement/) forbids bots. Bans are rare, but even the [developers of ArchiSteamFarm](https://github.com/JustArchiNET/ArchiSteamFarm/wiki/FAQ) cannot rule them out. The account bears the risk.

- **The login needs the Steam app.** LootPanel never asks for the password.
- **Click “Pause” to play.** Often the bot also notices by itself that the account is in use.
- **No cards?** Accounts that have not spent 5 US dollars at Steam do not get any.
- **At most ten Steam bots per server,** because they share one IP address. If many log in at once, Steam may block the address for a while, and the bot tries again after about 25 minutes.

## Coins and shop

Coins only exist in LootPanel. They cannot be bought or paid out. The casino shows what brings them.

- **Keys that users type in** need your approval in “Admin → Shop”. Codes that a Games Claimer has collected do not.
- **Search for the game when you type in a key.** Then the shop links its page at Steam or GOG. Without a choice, it links a game with exactly the same name by itself.
- LootPanel cannot check whether a key works. If one does not, refund the purchase there.
