# steam-store Specification

## Purpose

Claim what Steam gives away, without a browser, a container or a password.

## Requirements

### Requirement: Steam without a browser
LootPanel SHALL claim at Steam what usually costs something and is free for a while, for every games bot with a connected account, while the bot is on. It SHALL tell the risk before. DLCs only count if the owner wants them.

#### Scenario: A free game
- **WHEN** Steam gives away a game that the user does not have
- **THEN** LootPanel adds it to the library and notifies the user once it is there

### Requirement: Login with the app of Steam
Users SHALL confirm the login in the Steam app, with a QR code or a link on the same phone. LootPanel SHALL never see the password and SHALL store the login encrypted.

#### Scenario: Steam replaces the code
- **WHEN** the code is shown for a while
- **THEN** the panel shows the new one by itself

#### Scenario: The login ends
- **WHEN** Steam does not accept the login any more
- **THEN** the owner is asked to log in again
