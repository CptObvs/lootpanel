# games-claimer Specification

## Purpose
Claim games that stores give away for a while, and keep the codes.

## Requirements

### Requirement: One bot for all stores
One bot SHALL claim from all stores its owner chose, every few hours or once a day at a fixed time. Admins set the shortest interval.

#### Scenario: A daily time
- **WHEN** the owner chooses 18:00
- **THEN** the bot claims every day at 18:00

### Requirement: Guided store logins
The panel SHALL lead the owner through one login after another in the browser of the bot and SHALL NOT store the passwords of the stores.

#### Scenario: A login expires
- **WHEN** a store asks for a login again
- **THEN** the panel names the store and the owner is notified

#### Scenario: Nobody logs in
- **WHEN** the waiting time of the bot is over
- **THEN** the bot goes on with the other stores

### Requirement: Captchas are solved by people
LootPanel SHALL NOT solve captchas by itself. It asks the owner, and offers a link that claims the free games of Epic in the owner's own browser.

#### Scenario: A store asks for a captcha
- **WHEN** the bot meets a captcha while claiming
- **THEN** the panel offers to solve it by hand

### Requirement: Codes are not lost
Codes, for example from Prime Gaming, SHALL stay in the list until the owner marks them as redeemed. The owner SHALL be reminded once of each code that is still open after three days.

#### Scenario: A code arrives
- **WHEN** the bot receives a code for another store
- **THEN** the panel shows the code and where to redeem it

#### Scenario: A forgotten code
- **WHEN** a code is not marked as redeemed after three days
- **THEN** the owner gets one notification that names the game

### Requirement: What Epic gives away next
The link to the free games of Epic SHALL also say what is free next and when, if Epic has announced it.

#### Scenario: A week with an announcement
- **WHEN** Epic has announced the next free games
- **THEN** the panel names those that start first, but does not link them yet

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
