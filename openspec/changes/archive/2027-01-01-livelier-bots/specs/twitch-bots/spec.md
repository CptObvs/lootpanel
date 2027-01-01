## ADDED Requirements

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
