## MODIFIED Requirements

### Requirement: One bot for all stores
One bot SHALL claim from all stores its owner chose, with one switch, one place for the logins and one list. In its browser it looks every few hours or once a day at a fixed time, and admins set the shortest interval. Where LootPanel claims itself, it looks every few minutes.

#### Scenario: A daily time
- **WHEN** the owner chooses 18:00
- **THEN** the browser of the bot claims every day at 18:00

#### Scenario: No store needs the browser
- **WHEN** the owner has only chosen stores where LootPanel claims itself
- **THEN** the bot runs without opening a browser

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
LootPanel SHALL NOT solve captchas by itself. It asks the owner, and at Epic offers the login without the browser of the bot.

#### Scenario: A store asks for a captcha
- **WHEN** the bot meets a captcha while claiming
- **THEN** the panel offers to solve it by hand

## REMOVED Requirements

### Requirement: What Epic gives away next
**Reason**: The link to the games of the week is gone, because the bot claims them.
**Migration**: None.
