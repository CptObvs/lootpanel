# epic Specification

## Purpose
Claim the free games of Epic without a browser, a container or a password.

## Requirements

### Requirement: Epic without a browser
LootPanel SHALL claim the weekly free games of Epic for every games bot with a connected account, while the bot is on. It SHALL NOT ask for the password and SHALL tell the risk before.

#### Scenario: A new free game
- **WHEN** Epic gives away a game that is not in the library
- **THEN** LootPanel claims it and notifies the user once it is there

#### Scenario: Not free after all
- **WHEN** a game costs something at the moment of claiming
- **THEN** LootPanel does not claim it

#### Scenario: The bot is off
- **WHEN** the owner has stopped the bot
- **THEN** LootPanel claims nothing at Epic until it starts again

### Requirement: Captchas stay with the user
LootPanel SHALL stop at a captcha of Epic, tell the user once and link to the checkout in the list of the bot.

#### Scenario: Claimed by hand
- **WHEN** the user has claimed the game with the link
- **THEN** LootPanel notices it and does not try again

### Requirement: Logins are protected
Logins SHALL be stored encrypted, used by one bot only and deleted when the account is disconnected or the bot is deleted. Only the owner of the bot SHALL be able to log in.

#### Scenario: Epic ends a login
- **WHEN** Epic no longer accepts a login
- **THEN** LootPanel deletes it and asks the user to log in again

### Requirement: More than the weekly games
The bot SHALL also claim the free games for phones, and all games at 100% off if its owner wants that. A refused one sends no message.

#### Scenario: A discount
- **WHEN** an owner has turned on discounts and a publisher gives a game away
- **THEN** LootPanel claims it, but no DLCs

### Requirement: Editions
LootPanel SHALL treat an edition as owned only if the user has everything in it.

#### Scenario: Only the game is there
- **WHEN** an edition is free and the user has the game without the extras
- **THEN** LootPanel tries to claim the edition

### Requirement: Log in by confirming
Users SHALL connect an Epic account by logging in at Epic and confirming, without copying anything. LootPanel SHALL say that Epic may show another name.

#### Scenario: Confirmed
- **WHEN** the user has confirmed at Epic and comes back
- **THEN** the account is connected and the dialog closes

#### Scenario: Too late
- **WHEN** the login has ended before the user confirms
- **THEN** LootPanel says so and offers a new one

#### Scenario: Epic refuses this way
- **WHEN** Epic does not start such a login
- **THEN** the user logs in and pastes the address of the page afterwards

### Requirement: Epic wants a confirmation first
When Epic refuses a login until the user confirms something in their account, LootPanel SHALL say so. It SHALL NOT confirm anything or show an address from the answer.

#### Scenario: New terms
- **WHEN** Epic asks for a corrective action
- **THEN** the user is told to open epicgames.com, confirm it and connect again
