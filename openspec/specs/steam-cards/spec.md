# steam-cards Specification

## Purpose

Collect the trading cards of Steam games without the owner playing, with as little risk for the account as possible.

## Requirements

### Requirement: Collects trading cards
A Steam bot SHALL collect the trading cards of the games of one Steam account. It SHALL NOT trade, join groups or list the account publicly.

#### Scenario: Progress
- **WHEN** the bot is signed in
- **THEN** its owner sees the current game, the collected cards and those that are left

#### Scenario: The owner plays
- **WHEN** the account is in use
- **THEN** the bot waits and says so

### Requirement: Login with the Steam app
The owner SHALL log in by scanning a QR code with the Steam app. LootPanel SHALL never ask for the Steam password.

#### Scenario: Login needed
- **WHEN** a running bot is not signed in
- **THEN** its owner gets a notification and finds the QR code in LootPanel

#### Scenario: Another account
- **WHEN** somebody scans the code with an account other than the one of the bot
- **THEN** the login is refused

### Requirement: Choice of games
The owner SHALL be able to switch each game on or off without a restart, and to choose whether games found later are included.

#### Scenario: Only some games
- **WHEN** the owner switches all games off and one on, without new games
- **THEN** only the cards of this game are collected

### Requirement: Settings
The owner SHALL be able to choose which games come first, whether refundable and unplayed games are left out, and whether friends see the account online. By default refundable games are left out and the account appears offline.

#### Scenario: Refundable game
- **WHEN** a game can still be returned
- **THEN** the bot does not play it unless the owner allows it

### Requirement: Pause
The owner SHALL be able to pause the bot. The pause lasts until it is resumed or the bot is started again.

#### Scenario: Pause to play
- **WHEN** the owner pauses the bot
- **THEN** it stays signed in but plays nothing

### Requirement: Limits and warning
Users SHALL confirm the risk of a ban before they create a Steam bot. An account SHALL have at most one bot, and a server at most 10.

#### Scenario: Same account twice
- **WHEN** a second bot is created for the same account
- **THEN** it is refused

### Requirement: Free games on Steam
The Steam bot SHALL add games, and separately DLCs, that are free to keep for a limited time to the library if its owner has turned this on. Games that are only free to play for some days are left out.

#### Scenario: Off by default
- **WHEN** a Steam bot is new
- **THEN** it adds nothing to the library

#### Scenario: Steam refuses
- **WHEN** adding a game fails
- **THEN** the bot tries it again after six hours at the earliest

### Requirement: Status text
Owners SHALL be able to choose a text that friends see instead of the game.

#### Scenario: Empty
- **WHEN** there is no text
- **THEN** friends see the game
