# kick-drops Specification

## Purpose
Collect drops on Kick, but only run while there is something to collect.

## Requirements

### Requirement: Runs only for drops
Unless the owner turns it off, a Kick bot SHALL only run while campaigns for its games are open, checked every ten minutes. Without chosen games every campaign counts.

#### Scenario: Everything is claimed
- **WHEN** the bot has all drops of the open campaigns
- **THEN** it stops and shows that it waits for drops

#### Scenario: A campaign opens
- **WHEN** a campaign with drops for a chosen game begins
- **THEN** the waiting bot starts by itself

#### Scenario: The login is still open
- **WHEN** a bot is not signed in yet, or was started less than 15 minutes ago
- **THEN** it is not stopped for lack of drops

### Requirement: Login by app or token
The owner SHALL be able to log in with a QR code and the Kick app, or with a session token.

#### Scenario: Login with the app
- **WHEN** the owner confirms the code within five minutes
- **THEN** the bot is signed in

### Requirement: Choice of drops
Owners SHALL be able to collect drops of games without a linked account last or not at all, to leave out drops that need a subscription, and to turn off the daily rewards.

#### Scenario: Without subscriptions
- **WHEN** an owner leaves out subscription drops
- **THEN** the bot does not watch for them after the next start
