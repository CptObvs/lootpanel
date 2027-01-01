# twitch-bots Specification

## Purpose
Collect channel points and drops on Twitch with one bot, or only drops with another.

## Requirements

### Requirement: Points from chosen streamers
The points bot SHALL watch the streamers its owner lists: what it has begun to watch, open watch streaks, weekly rewards and drops first, then in the order that the owner chose. The panel SHALL show points per streamer and day.

#### Scenario: Points are earned
- **WHEN** the bot earns points from a streamer
- **THEN** the total and the chart of the day grow

### Requirement: Points are never risked unasked
Predictions and community goals SHALL be off until the owner turns them on, because both can cost points.

#### Scenario: A new points bot
- **WHEN** a user creates a points bot
- **THEN** it neither bets nor pays into community goals

### Requirement: Login with a code
The points bot SHALL log in with a code that its owner enters at Twitch. The panel SHALL never ask for a Twitch password. An expired code SHALL be replaced, and a login that Twitch no longer accepts SHALL lead to a new code.

#### Scenario: The bot waits for a login
- **WHEN** the bot prints a new code
- **THEN** the panel shows the code with a link to Twitch

#### Scenario: Nobody enters the code
- **WHEN** 30 minutes have passed
- **THEN** the panel shows a new code without another notification

#### Scenario: The login was revoked
- **WHEN** Twitch refuses the login
- **THEN** the owner gets a new code within an hour

#### Scenario: A wrong name
- **WHEN** Twitch does not know the name of the user
- **THEN** the panel says so instead of showing codes that cannot work

#### Scenario: Twitch has problems
- **WHEN** the login cannot be checked
- **THEN** the bot keeps it

### Requirement: One bot for points and drops
The points bot SHALL also claim drops while it watches, unless its owner turns that off. The panel SHALL name both Twitch bots after what they collect, and list the drops of both.

#### Scenario: Create a Twitch bot
- **WHEN** a user creates a bot for Twitch
- **THEN** they choose between a bot for streamers they pick and one that finds streamers for their games

#### Scenario: The other bot exists
- **WHEN** a user with one kind of Twitch bot is about to create the other
- **THEN** the panel says that both collect drops

#### Scenario: A drop along the way
- **WHEN** the points bot claims a drop
- **THEN** the panel lists it with campaign and game, and it counts on the leaderboard

### Requirement: Drops without streamers
The drops bot SHALL look for streams with drops by itself, for the games its owner chose. While there is nothing to collect for them, it SHALL stop and look again every two hours.

#### Scenario: No streamers needed
- **WHEN** a user creates a drops bot
- **THEN** the panel does not ask for streamers

#### Scenario: Nothing to collect
- **WHEN** no chosen game has drops
- **THEN** the bot sleeps, and the panel still says why

### Requirement: Betting styles
Betting SHALL offer careful, balanced and bold as ready-made styles next to custom values.

#### Scenario: Betting carefully
- **WHEN** a user picks the careful style
- **THEN** the bot bets with its values after the next start

### Requirement: Subscriptions first
Owners SHALL be able to let the bot watch streamers they subscribe to before the others. Only a watch streak or a drop still comes first.

#### Scenario: Two subscriptions
- **WHEN** the setting is on and two subscribed streamers are live, without a streak or drop to get
- **THEN** the bot watches these two, whatever the order of the list

### Requirement: Only while live
Points miners SHALL run only while one of their streamers is live, if their owner wants that.

#### Scenario: The last stream ends
- **WHEN** no streamer has been live for ten minutes
- **THEN** the bot stops and waits for the next stream

#### Scenario: Twitch does not answer
- **WHEN** LootPanel cannot find out who is live
- **THEN** running bots keep running

### Requirement: Savings goals
Owners of a points bot SHALL be able to save for one reward per streamer, chosen from the rewards of the channel or as a number of points. The panel SHALL show the progress and an estimate of the days left. It SHALL NOT redeem anything.

#### Scenario: Enough points
- **WHEN** the points of a streamer reach the goal
- **THEN** the owner gets one notification

#### Scenario: Others still need points
- **WHEN** a goal is reached and another streamer without a goal, or below it, is live and brings points
- **THEN** the bot prefers the other one. Only watch streaks and drops still come first

#### Scenario: The goal changes while the bot runs
- **WHEN** the owner sets or removes a goal
- **THEN** the bot follows it after the next start, and the panel says that a restart is needed

#### Scenario: Points were spent
- **WHEN** the points fall below a goal that was reached
- **THEN** the goal starts again

#### Scenario: No list of rewards
- **WHEN** Twitch lists no rewards for a channel
- **THEN** the owner can still type a number of points

### Requirement: A bot that earns nothing is noticed
The panel SHALL warn the owner when a running points bot gets no points for three hours although one of its streamers is live.

#### Scenario: Points stand still
- **WHEN** this happens
- **THEN** the bot says so and the owner gets one notification per run

#### Scenario: Nobody is live
- **WHEN** no streamer is live
- **THEN** there is no warning

### Requirement: Missing streamers are marked
A streamer whose name Twitch no longer knows SHALL be marked in the list.

#### Scenario: A renamed channel
- **WHEN** Twitch does not know a name twice in a row
- **THEN** the list says that it no longer exists

### Requirement: Lost login of the drops bot
The panel SHALL show when a running drops bot has been waiting for its Twitch login for three minutes, notify the owner at most once per run and pay no coins for it meanwhile. An unclear answer of the bot SHALL NOT count as a missing login.

#### Scenario: The login is lost
- **WHEN** a drops bot waits for a login for three minutes
- **THEN** the owner gets one notification, and the bot shows a button that opens the miner

### Requirement: Claimed drops are reported
The owner of a Twitch bot SHALL get one notification about new drops, whichever of the two bots claimed them. Drops older than a day SHALL NOT be reported.

#### Scenario: The drops bot claims something
- **WHEN** the drops bot has claimed a drop
- **THEN** the owner gets a notification within a few minutes

### Requirement: Unlinked games are noticed
The panel SHALL tell the owner of a drops bot when a chosen game has open rewards that Twitch only gives to a linked game account. It SHALL notify once per campaign and only link to Twitch itself.

#### Scenario: A chosen game is not linked
- **WHEN** an active campaign of a chosen game is not linked
- **THEN** the page of the bot names the game with a link to Twitch, and the owner gets one notification

#### Scenario: Only badges and emotes
- **WHEN** the open rewards of the campaign are badges or emotes
- **THEN** there is no warning

### Requirement: Nothing to collect
The page of a drops bot with chosen games SHALL say when none of them has open drops, and name games that do.

#### Scenario: No drops for the chosen games
- **WHEN** no campaign of a chosen game has open drops
- **THEN** the page says so and names up to a few other games with drops

### Requirement: Watching now
The page of a running Twitch bot SHALL show which streams it watches, how far its next drop is, and that Twitch only counts two streams at a time and drops on one of them.

#### Scenario: A campaign runs
- **WHEN** the bot watches a stream with drops
- **THEN** the page shows the next drop, the time that is left and which drops are already claimed

#### Scenario: Two bots
- **WHEN** another Twitch bot of the same user runs
- **THEN** the page says that they share the streams on the same account

### Requirement: Choose the channel
The user SHALL be able to choose which channel the drops bot watches, and to let it choose again.

#### Scenario: Another channel
- **WHEN** the user chooses a channel with drops
- **THEN** the bot watches that one until the user chooses "Automatic" or the bot restarts

### Requirement: Outdated scripts are noticed
A points bot that still runs an older script of LootPanel SHALL be treated like a bot with an outdated image.

#### Scenario: After an update of LootPanel
- **WHEN** the script has changed since the bot started
- **THEN** the bot offers the update, and is restarted by itself if the admin has allowed that

### Requirement: Lightweight miner
Owners of a points bot SHALL be able to choose a miner that needs far less memory. The panel SHALL say what it cannot do and hide the settings it ignores. The login SHALL be kept when switching to it.

#### Scenario: Saving memory
- **WHEN** an owner turns the setting on and restarts the bot
- **THEN** it collects points and drops, but does not bet, join chats or support community goals

### Requirement: New points bots rest
A new points bot SHALL only run while one of its streamers is live, until its owner changes that.

#### Scenario: Nobody is live
- **WHEN** a new points bot is on and no streamer is live
- **THEN** it has no container
