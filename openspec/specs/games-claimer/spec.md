# games-claimer Specification

## Purpose
Claim games that stores give away for a while, and keep the codes.

## Requirements

### Requirement: One bot for all stores
One bot SHALL claim from all stores its owner chose, with one switch, one place for the logins and one list. In its browser it looks at each start and then every few hours or once a day at a fixed time, and admins set the shortest interval. Where LootPanel claims itself, it looks every few minutes.

#### Scenario: A daily time
- **WHEN** the owner chooses 18:00
- **THEN** the browser of the bot claims every day at 18:00

#### Scenario: No store needs the browser
- **WHEN** the owner has only chosen stores where LootPanel claims itself
- **THEN** the bot works without a container

### Requirement: Guided store logins
The panel SHALL lead the owner through one login after another: in the owner's own browser where LootPanel claims itself, otherwise in the browser of the bot. It SHALL NOT store the passwords of the stores.

#### Scenario: A login expires
- **WHEN** a store asks for a login again
- **THEN** the panel names the store and the owner is notified

#### Scenario: Nobody logs in
- **WHEN** the waiting time of the bot is over
- **THEN** the bot goes on with the other stores

#### Scenario: A new bot
- **WHEN** the owner has logged in to the last chosen store
- **THEN** the bot starts by itself

### Requirement: Captchas are solved by people
LootPanel SHALL NOT solve captchas by itself, it asks the owner. The bot SHALL NOT open Epic in its browser, because nearly every visit there ends at a captcha.

#### Scenario: A store asks for a captcha
- **WHEN** the bot meets a captcha while claiming
- **THEN** the panel offers to solve it by hand

#### Scenario: Epic is not connected
- **WHEN** Epic is chosen but no account is connected
- **THEN** the bot leaves Epic out and the panel asks for the login

### Requirement: Codes are not lost
Codes, for example from Prime Gaming, SHALL stay in the list until the owner marks them as redeemed. The notification about a game SHALL say if its code is still to be redeemed, and the list SHALL link to the page for it at GOG and Legacy Games. The owner SHALL be reminded once of each code that is still open after three days, or after one day at Legacy Games, whose codes expire soon.

#### Scenario: A code arrives
- **WHEN** the bot receives a code for another store
- **THEN** the panel shows the code and where to redeem it

#### Scenario: A forgotten code
- **WHEN** a code is not marked as redeemed after three days
- **THEN** the owner gets one notification that names the game

#### Scenario: A code for Legacy Games
- **WHEN** it is not marked as redeemed after a day
- **THEN** the owner gets one reminder

### Requirement: The login browser works like that of the bot
The browser for logins SHALL offer the same abilities as the one the bot claims with, and SHALL NOT pretend to be another device.

#### Scenario: A server without a graphics card
- **WHEN** a store checks the login with a captcha that needs WebGL
- **THEN** WebGL is available

### Requirement: No messages of its own
The bot SHALL NOT send messages itself. LootPanel reports logins, captchas and new games the way its user has chosen.

#### Scenario: A login is due
- **WHEN** a store waits for a login
- **THEN** the owner gets one message, not two

### Requirement: Games first
The page of the bot SHALL show the newest games first and keep statistics and console closed. Codes and games that were not claimed SHALL be one click away.

#### Scenario: Codes to redeem
- **WHEN** the bot has codes
- **THEN** a filter shows only them, with their number

### Requirement: Stores to choose from
The panel SHALL offer Epic, Prime Gaming, GOG and Steam. A store that was chosen earlier stays.

#### Scenario: An older choice
- **WHEN** a bot still claims at another store
- **THEN** that store is listed until the owner removes it

### Requirement: Last call
LootPanel SHALL tell the owner once when a free game at Epic or GOG ends within twelve hours and could not be claimed, unless the login has ended.

#### Scenario: The store keeps failing
- **WHEN** a game is still missing twelve hours before its end
- **THEN** the owner gets one notification to claim it themselves

### Requirement: Only what still matters
The list SHALL leave out games that could not be claimed for more than two weeks. A code SHALL say if its owner already has the game in another store.

#### Scenario: A code for a known game
- **WHEN** a code is for a game that the owner has at another store
- **THEN** the list names that store, so the code can go to somebody else

### Requirement: No memory for waiting
The container of the bot SHALL only exist while it searches or waits for its owner. The panel SHALL show when the next search is and offer one right now.

#### Scenario: The search is over
- **WHEN** the bot has visited all stores
- **THEN** its container stops and comes back for the next search

### Requirement: No login is asked for twice
The bot SHALL leave out a store in its browser when nobody has finished its login, until the owner tries again.

#### Scenario: The next search
- **WHEN** nobody has logged in to a store during a search
- **THEN** the next search does not open its login page, and the panel still asks for the login
