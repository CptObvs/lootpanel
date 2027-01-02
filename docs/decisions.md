[← LootPanel](../README.md)

# Decisions

Why something is in LootPanel, or not. New decisions go to the top of their list, one short line each. Before you propose something, look for it in [later, maybe](#later-maybe) and [rejected](#rejected): the reason often still holds.

How single changes were built is in the `design.md` files in [`openspec/changes/archive`](../openspec/changes/archive).

## Built

### 1.11.1

| What | Why |
|---|---|
| Bets in the casino bring XP by their height, without a daily limit and whether they win or not | Wish of the owner. `Experience.ofCasino` takes the root of all bets of a day: 100 coins bring 20 XP, 10,000 bring 200. So playing always brings something, but the leaderboard does not belong to those who only bet. |
| `casino_stakes` keeps the coins of each day, not the XP | The formula can change later, also for the past. |
| The level is above the games and stays in sight | The reward has to be seen where it is earned, also on phones. |

### 1.11.0

| What | Why |
|---|---|
| Ranks, tool levels and relics in Gold Rush have no last level | The owner had bought every talent after some days. Prices grow faster than the strength, so it goes on slowly. |
| Chests of bosses hold relics, one in ten is golden | Something to look forward to that gold cannot buy. Chests of bosses beaten earlier count as well. |
| Goals bring coins and 5% for everything | There is always something close to being finished. |
| Bets up to 5,000 | Wish of the owner: with more coins an hour, 500 was nothing. |
| A pot at the blackjack table, filled with 5% of lost bets | A reason to play together. It is paid from losses, so there are no coins out of nothing. |
| Splitting only once, 21 after it is no blackjack, two decks | Usual rules, and two hands still fit on a phone. |

### 1.10.1

| What | Why |
|---|---|
| A drop counts once per user, by its id at Twitch | Two bots with the same account both tell it, seconds apart. Name and time are not enough, because different drops share them. With two accounts, the same drop also counts once, like games. |

### 1.10.0

| What | Why |
|---|---|
| A bot with an outdated script counts as outdated | Two points bots still ran a script from before drops were noted, so their drops were missing. Only the image was compared. |
| Bot pages show what a Twitch bot watches and its next drop | Wish of the owner. The bots know it anyway, and it makes the limit of Twitch visible. |
| The user chooses the channel of the drops bot, not its order of streams | The bot offers exactly that. It forgets the choice when it restarts. |
| A hint if two Twitch bots run, but no lock | LootPanel does not know whether both use the same account. |
| Further drops of a day bring 5 XP each, up to 10 | Somebody who collected 20 a day stood next to somebody with 2. Without a limit, drops would outweigh everything else. |
| The leaderboard shows where the XP come from | Wish of the owner for a ranking that makes sense. Ranking by a single number of loot would only reward one kind of bot. |
| Helpers learn talents for gold, and a full team is faster | Gold had nothing to buy but more of the same. Talents stay when moving on, as steps towards something lasting. |
| Every helper moves in its own rhythm | They all did the same hop every two seconds. |
| A points miner of our own in [Blood](https://github.com/anomalyco/blood), for one bot at a time | Wish of the owner, to run 100 bots on a server with 8 GB. It waits with 6 MB, the Python miner needs 65 to 88. Blood is in an early stage and its wrapper around the proven AWS-LC is unaudited. No real account has used it yet, so it is a setting and off at first. |
| It neither bets nor joins chats or supports community goals | All three cost points or a second connection. Whoever wants them keeps the Python miner. |
| It sends the minutes watched with `curl` | That one server of Twitch does not speak TLS 1.3, and Blood nothing older. The event contains no login. |
| New points bots only run while somebody is live | A bot that is off needs nothing. |
| The Python miner gets two memory arenas | About a fifth less memory under load, because it has a thread for nearly everything. |
| No bot starts when less than 650 MB are free | The server has no swap. Without a limit, Linux would end any program, maybe the database. |
| A store whose login nobody finished is left out until the owner tries again | Every further attempt opens a login page and brings captchas. We ask less often instead of bypassing them. |
| Who is online, greetings and digging together over the existing live updates | A WebSocket would be a second connection with a login of its own, for messages that the browser can just as well post. |
| Greetings are three fixed pictures | As at the roulette table: nothing that somebody has to moderate. |

### 1.9.0

| What | Why |
|---|---|
| A new mine makes everything ×1.5 as strong, and tool and some helpers come along | Wish of the owner: moving on only took something away. Simulated: back at the old depth after 2 to 4 minutes, then something new. |
| The exit is 3 deeper in every new mine | Otherwise the strongest way would be the same short mine all day. |
| Bots stop while they have nothing to do, instead of being paused by Docker | A paused container keeps its memory, a stopped one frees it. |
| The Games Claimer has a container only for a search, and none at all without a store for its browser | It held 221 MB to wait for the next day. |
| Every start of the Games Claimer searches | The container exists for nothing else now. The switch for it is gone. |
| The drops bot looks again every two hours | Only the bot itself learns of new drops, and they last for hours at least. |
| Steam cards bot does not sleep | Only the bot knows whether new cards have dropped in. Not tested with a real account. |
| Claiming at Steam without a browser, with the login of the Steam app | A bot for Epic, GOG and Steam needs no container any more. Before, we left this to the Steam bot, which not everybody has. |
| The shop finds the page of a game by itself if the name is exactly the same | Wish of the owner. Codes from bots and older offers had no link, and buyers lost it. A wrong link would be worse than none. |
| Java without its second compiler, with compact headers and a small start | Measured in the image: 329 instead of 432 MB, and logins are as fast as before. |
| Actions in CI fixed to a commit, Dependabot proposes new ones | A tag can be moved to other code. |

### 1.8.0

| What | Why |
|---|---|
| Gold Rush in six worlds with bosses, everybody starts again | Wish of the owner: always the same chests were boring. Only the owner had played so far. |
| No story in Gold Rush | Built and removed again. The owner: nobody reads it, the game explains itself. |
| Moving on raises the coins by the hour, with the logarithm of the stars | Wish of the owner: people bet 100 and more. Every star counts, but nobody gets rich by moving on all day. |
| Coins for drops and bosses, with a limit for each day | Playing pays off more than waiting, but a program that clicks does not. |
| Acid mine removed, its theme is a world of Gold Rush | A misunderstanding, the owner did not want another game. |
| Roulette is a strip again, without a wheel | The owner likes it better, and it stays in sight on a phone. |
| Reactions at the roulette table, three fixed pictures | Something to do while waiting, without texts that somebody has to moderate. |
| Keys are linked to their game by a search at Steam and GOG | Sellers do not have to look for the page. The server asks, so browsers do not contact the stores. |
| No search at Epic | Its only search is a page behind a captcha. |
| Only pages of games can be linked in the shop | Everybody sees the links, so nobody can send others to another site. |
| Games that failed more than two weeks ago are left out | The bot tries again as long as a game is free. Nobody can claim them any more. |

### 1.7.0

| What | Why |
|---|---|
| Docs in English, one README per repository | Wish of the owner: shorter, and each fact in one place only. |
| Gold Rush brings coins by the hour, 3 and 1 more for each vault ever opened | Wish of the owner: a lasting source of coins for the casino. Coins wait for 24 hours at most. |
| Daily Code removed | Wish of the owner: nobody needs it beside Gold Rush, the casino and the daily chest. Experience from it stays. |
| Helpers of Gold Rush visibly work, the whole scene can be clicked | They stood around, and nobody saw what they were for. |
| Gold, coins and channel points have their own pictures | They looked the same and got mixed up. |
| One blackjack table for everyone, six seats, one dealer | Like roulette, everyone sees the others play. Alone, the cards still come at once. |
| Blackjack: 30 seconds to think after each move, 12 seconds between rounds with others | Nobody can block the table, and the others can join again. |
| Roulette and blackjack share `SharedRound` in the web app | Version check, reconnect and deadline are the same. |
| The balance updates after the last card or the spin | Otherwise it gives the result away. |
| The app starts without a connection, only Gold Rush is playable then | Hits can wait to be counted. Buying needs the server, so nobody can cheat. |
| Own service worker (`push.js`) instead of `@angular/service-worker` | It existed for notifications already. It asks the server first, so an update never gets stuck. |
| Offline is what failed requests say, not only `navigator.onLine` | A phone with bad reception still claims to be online. |
| The saved Gold Rush game outlives an expired session, but not a logout | Hits that were not sent yet would be lost. |
| Points bot leaves a streamer whose savings goal is reached, but only while another one still brings points | The miner looks up its limit at every choice, so no restart is needed, and the bot never idles. |
| Drops of the Twitch Drops bot are reported | The miner gives its history over HTTP now, so the guard did not have to change. |
| Hint when a chosen game is not linked, only for the Twitch Drops bot | Without chosen games, nobody knows what the user wants. The link goes to Twitch itself, never to an address from the bot. |
| “Play together” only lists exact titles that Steam knows as online co-op or PvP | A wrong match is worse than none. |
| An empty answer of Steam counts as no answer | Steam does that when it is asked too often. Stored as “not found”, it would stay wrong forever. |
| Games Claimer page: games first, statistics and console folded | It finds something about once a week. Codes and missed games are the only cases where the user has to act. |
| Link to the bot's project next to “Back” | Inside the console, nobody saw it. |

### 1.6

| What | Why |
|---|---|
| Words that players use in English stay English in the German texts | Literal translations sounded wrong. |
| Savings goals never redeem anything | That is up to the user. The rewards come from Twitch without a login. |
| Warning when a points bot earns nothing for three hours | The most common silent failure. It is about the whole bot, because Twitch only counts two streams. |
| Renamed streamers are marked after two answers in a row | A single answer can have gaps. |
| Landing page only with `PUBLIC_URL`, as two static HTML pages | Prerendering the app would be much more work for nothing: everything else is behind the login. |
| The bot is called “Games Claimer” everywhere | “Free games” sounded as if LootPanel offered games. |
| Daily limits for experience: 3 games, 2 drops, 3,000 points | A new bot claims the games of months on its first day and decided the leaderboard. |
| Experience but no coins for having the page open | Ad networks forbid rewards for visits, and ads should stay possible. |
| Shared shaft pays helpers when they open the game | So two users never lock each other in the database. |
| Badges for a day only from a fixed list | Somebody would have to check free text. |
| Every world of Gold Rush has its own picture | Drawn in VectorCraft on 160 x 90 pixels, `public/mine` of the web app. The place is recognised instead of read. |
| The best buy for the gold is marked | The server says how much faster one more helper makes everything, the web app compares it with the price. |
| Bars and pictures before sentences | How far something is can be seen in a bar, and every amount has the picture of what it is. Texts stay for screen readers and as tooltips. |
| Icons and colours of Gold Rush are not for sale | They show how deep somebody was. |
| The leaderboard sorts by experience, not coins | Otherwise every purchase would cost places. |
| Acid mine for everyone below 10 coins, every 30 minutes | Whoever lost everything can always come back. |
| Points miner asks for a new code after 30 minutes and checks its login every hour | It would wait forever, or run on with a revoked login. Only a clear no from Twitch deletes the login. |
| Lost login of the Twitch Drops bot is reported after three minutes | It needs that long to restore its login after a start. An unclear answer never counts as lost. |
| Links to redeem codes only for GOG and Legacy Games | Addresses from a bot are untrusted. One is built by LootPanel, the other has to lead to legacygames.com. |
| Last call twelve hours before a missed game ends | Not earlier, because some offers only last a day. |
| Epic wants a confirmation in the account: LootPanel only says so | Only the user may agree to terms. |

### 1.5

| What | Why |
|---|---|
| Everybody at the roulette table is visible, also those hidden from the leaderboard | Whoever plays sits there for all to see. |
| Bots, invitations and experience are not for sale | They burden the server, bypass the admin or make the leaderboard worthless. |
| Codes from the own loot go to the shop without approval | They provably come from the bot. Keys typed in by users need an admin. |
| Epic never in the browser of the bot | Nearly all captchas came from there. |
| Only Epic, Prime Gaming, GOG and Steam can be chosen | They work reliably. Whoever chose another one earlier keeps it. |
| Epic login by confirming a code, started with the client id of Fortnite on the Switch | The launcher may not use this login. Without a code, the user pastes the address instead. |
| GOG login by pasting an address | GOG has no login with a code. Catching the address would need a browser extension. |
| One bot for all stores, Epic and GOG included | Whoever turns the bot on expects it to claim everything. |
| 100% discounts at Epic only on request | Mostly small games that not everybody wants. |
| Gold Rush has its own gold | A clicker would make the coins and the shop worthless. |

### 1.4 and older

| What | Why |
|---|---|
| LootPanel claims at Epic itself, like its launcher | No browser, container or password. Epic does not provide for it, so users confirm the risk. |
| The same is not possible for Twitch and Kick | Both check for a real browser. It would need disguise. |
| Coins cannot be bought or paid out, bets up to 5,000 (500 before 1.11) | Otherwise the casino would be gambling. |
| Coins for at most five bots, twice as many for those that wait | Nobody should run useless bots, and saving memory should pay off. |
| New accounts start without coins | Otherwise it pays off to invite yourself. |
| Steam bot adds free games with `addlicense`, off by default | No browser and no captcha, but it changes the library. |
| The Games Claimer sends no messages itself | LootPanel already does, so they came twice. |
| Login browser with `--ignore-gpu-blocklist` | Without a graphics card there was no WebGL. It does not pretend to be another device. |
| One switch per kind of notification, for push and Discord together | Otherwise there would be twice as many. |
| Steam cards with [ArchiSteamFarm](https://github.com/JustArchiNET/ArchiSteamFarm), login only by QR code | Needs about 75 MB, and LootPanel never sees a password. |
| Drops of the points bot are noted by a hook in `claim_drop` | The output names neither campaign nor game. |
| List of giveaways from [GamerPower](https://www.gamerpower.com/api-read) | Free and without a key. It requires a visible link. No images, so that it does not see visitors. |
| Points miner of [mpforce1](https://github.com/mpforce1/Twitch-Channel-Points-Miner) | The original finds no drops since July 2026. |
| Kick bots only run while there are drops | Saves memory. |

## Later, maybe

| What | What is missing |
|---|---|
| Rescue watch streaks with the points bot that only runs while live | Check with a real account whether a short start in time is enough. |
| Hint when Twitch itself has an outage | A source that is reliable, otherwise bots get blamed or excused wrongly. |
| Activate Steam keys and codes for GOG with the connected account | A wrong try can block an account for a while. Try with real keys first. |
| Kick miner 2 | Login, addresses and files differ from 1.x. Check with a real account first. |
| Alert for drops of the own games without a bot | Twitch only shows campaigns after a login. Possible for Kick. |
| Steam points shop: free stickers and avatars ([FreePointsShop](https://github.com/DevSplash/FreePointsShop)) | The Steam bot has to prove itself first. A plugin has to fit the version of ArchiSteamFarm. |
| Give coins to others | Second accounts could get around the limit of paid bots. |
| Alert when the whole server is down ([Healthchecks](https://healthchecks.io)) | Needs an account at another service. |
| Kick campaigns with rewards and end | The API is undocumented, the unit of the required time unconfirmed. |
| Weekly summary by push or Discord | Nothing, `LeaderboardServiceImpl.loot` has the numbers. |
| Value of the claimed games | Needs slow requests in the background, and Steam does not have every game. |
| SHiFT codes for Borderlands ([AutoSHiFt](https://github.com/zarmstrong/autoshift)) | LootPanel would have to store a password. |
| Message about new games at Epic | Only with a switch of its own, otherwise twice for users of the Games Claimer. |
| Seasons for the leaderboard | First see whether the games are used. |

## Rejected

| What | Why |
|---|---|
| Duels between users (existed in 1.3) | Removed on request. Roulette, blackjack and Gold Rush are enough. |
| Rewriting the other bots | Their value is that somebody adapts them to changed websites almost every week. LootPanel only does what works without a browser. |
| A fork of the Games Claimer | 18 versions in five months, we could not keep up. Better report bugs there. |
| [Blood](https://github.com/anomalyco/blood) for more than the points miner | Everything can change before 1.0. The Games Claimer needs a real browser for Prime, in whatever language it is written. |
| Claiming at Prime Gaming ourselves | Needs the cookies of an Amazon account, which also has purchases. The Games Claimer can do it. |
| Signed images and a list of their parts (SBOM) | Nobody checks them yet, and CI would need more foreign actions. |
| Java with an AOT cache | Saves start time, not memory, and needs a run of the app while the image is built. |
| Claiming at itch.io, IndieGala, Ubisoft and Microsoft ourselves | No login for programs. It would need passwords, copied cookies or disguise. |
| [ItchClaim](https://github.com/Smart123s/ItchClaim) as a bot | Needs the password and bypasses Cloudflare. |
| Free assets at Fab | Epic's checkout with a captcha, and everyone has to accept the licence first. |
| Accepting terms of stores automatically | That is a contract, which only the user can agree to. |
| Services that solve captchas, or hiding from bot detection | Endangers the accounts of the users. |
| Plugins for free packages at Steam ([FreePackages](https://github.com/Citrinate/FreePackages), [ASFFreeGames](https://github.com/maxisoft/ASFFreeGames)) | One floods the library, the other has had no release since March 2025. The built-in command is enough. |
| Trading, market and levelling up at Steam | Moves things of value, and mistakes cannot be undone. |
| Discord Quests | Discord forbids automated accounts and banned some for it in 2026. |
| Microsoft Rewards, and the stores of PlayStation and Xbox | Bots are forbidden, or the account holds payment data. |
| Drops at YouTube, Rumble, Trovo and Bilibili | No maintained bot, a Google account on the server, a platform that has announced its end, or only for Chinese accounts. |
| [GrubDrops](https://github.com/grubdrops/grubdrops) | Nothing new, and it wants access to Docker. |
| Check-in at HoYoLAB | For few games, and the cookie gives access to the game account. |
| Drops calendar of ttv-alerts.com | Its terms forbid passing the list on. |
| Deals of CheapShark | Would turn a panel for loot into a shopping site. |
| Discord bot for free games | The Games Claimer and the list of GamerPower cover it. |
