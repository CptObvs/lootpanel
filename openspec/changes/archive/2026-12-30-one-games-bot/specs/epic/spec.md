## RENAMED Requirements

- FROM: `### Requirement: Epic without a bot`
- TO: `### Requirement: Epic without a browser`

## MODIFIED Requirements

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
