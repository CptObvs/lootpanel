# twitch-bots Specification

## Purpose
Collect channel points and drops on Twitch with one bot, or only drops with another.

## Requirements

### Requirement: Points from chosen streamers
The points bot SHALL watch the streamers its owner lists: open watch streaks and drops first, then in the order that the owner chose. The panel SHALL show points per streamer and day.

#### Scenario: Points are earned
- **WHEN** the bot earns points from a streamer
- **THEN** the total and the chart of the day grow

### Requirement: Points are never risked unasked
Predictions and community goals SHALL be off until the owner turns them on, because both can cost points.

#### Scenario: A new points bot
- **WHEN** a user creates a points bot
- **THEN** it neither bets nor pays into community goals

### Requirement: Login with a code
The points bot SHALL log in with a code that its owner enters at Twitch. The panel SHALL never ask for a Twitch password.

#### Scenario: The bot waits for a login
- **WHEN** the bot prints a new code
- **THEN** the panel shows the code with a link to Twitch

### Requirement: One bot for points and drops
The points bot SHALL also claim drops while it watches, unless its owner turns that off. The panel SHALL name both Twitch bots after what they collect, and list the drops of both.

#### Scenario: Create a Twitch bot
- **WHEN** a user creates a bot for Twitch
- **THEN** they choose between "Points + drops" from their streamers and "Drops only" for their games

#### Scenario: The other bot exists
- **WHEN** a user with one kind of Twitch bot is about to create the other
- **THEN** the panel says that both collect drops

#### Scenario: A drop along the way
- **WHEN** the points bot claims a drop
- **THEN** the panel lists it with campaign and game, and it counts on the leaderboard

### Requirement: Drops without streamers
The drops bot SHALL look for streams with drops by itself, for the games its owner chose.

#### Scenario: No streamers needed
- **WHEN** a user creates a drops bot
- **THEN** the panel does not ask for streamers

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
