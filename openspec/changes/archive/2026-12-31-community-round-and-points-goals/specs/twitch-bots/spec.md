## MODIFIED Requirements

### Requirement: Points from chosen streamers
The points bot SHALL watch the streamers its owner lists: what it has begun to watch, open watch streaks, weekly rewards and drops first, then in the order that the owner chose. The panel SHALL show points per streamer and day.

#### Scenario: Points are earned
- **WHEN** the bot earns points from a streamer
- **THEN** the total and the chart of the day grow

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

#### Scenario: Twitch has problems
- **WHEN** the login cannot be checked
- **THEN** the bot keeps it

## ADDED Requirements

### Requirement: Savings goals
Owners of a points bot SHALL be able to save for one reward per streamer, chosen from the rewards of the channel or as a number of points. The panel SHALL show the progress and an estimate of the days left. It SHALL NOT redeem anything.

#### Scenario: Enough points
- **WHEN** the points of a streamer reach the goal
- **THEN** the owner gets one notification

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
