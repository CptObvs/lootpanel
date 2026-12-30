# server-care Specification

## Purpose
Keep the server healthy with little work for the admin.

## Requirements

### Requirement: Backups
The database SHALL be saved every night. Admins can create, download and restore backups. Before a restore the current state is saved.

#### Scenario: A restore
- **WHEN** an admin restores a backup
- **THEN** all bots stop, the current state is saved, and everyone logs in again

### Requirement: Checks
Docker, database, storage, memory, internet, backups, password, bots and updates SHALL be checked every night and on demand.

#### Scenario: A problem
- **WHEN** a check finds a problem
- **THEN** the admin area names it

### Requirement: Updates
New versions of the bots and of LootPanel SHALL be looked up every night. Bots change at their next restart, or by themselves if the admins want that. LootPanel itself is only updated on the server.

#### Scenario: A new bot version
- **WHEN** a newer image exists
- **THEN** it is downloaded, and running bots are marked as outdated

### Requirement: Logins outlive a mistake
Folders without a bot in the database, for example after a restore, SHALL only be set aside when an admin cleans up, and deleted after 30 days at the earliest. Deleting a bot deletes its folder at once.

#### Scenario: A bot returns
- **WHEN** a restored backup contains a bot whose folder was set aside
- **THEN** the bot gets its folder back

### Requirement: Notifications
Users SHALL choose whether they are told about failed bots, missing logins, new games and new drops, on their devices or by Discord. Drops of the bot that only collects drops are not reported.

#### Scenario: A bot fails for good
- **WHEN** the last restart of a bot failed
- **THEN** its owner is notified

#### Scenario: Old drops
- **WHEN** a bot tells about a drop that is known or older than a day
- **THEN** nobody is notified

### Requirement: Notifications by kind
Users SHALL be able to turn off each kind of notification, for browsers and Discord together. A notification in a browser SHALL open the page it is about.

#### Scenario: Only logins
- **WHEN** a user turns off everything except logins
- **THEN** new games are not reported any more, but a login that is due is

#### Scenario: A click
- **WHEN** a user clicks a notification about a bot
- **THEN** the page of this bot opens, also in a LootPanel that is already open

### Requirement: Challenges are reported
Users SHALL be told when somebody challenges them, unless they turned this kind off.

#### Scenario: A challenge
- **WHEN** a user is challenged to a duel
- **THEN** they get a notification that opens the page with the games
