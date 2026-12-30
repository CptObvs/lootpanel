# gog Specification

## Purpose

Claim the giveaways of GOG without a browser, a container or a password.

## Requirements

### Requirement: GOG without a bot
LootPanel SHALL claim the giveaways of GOG for every user who has connected an account, with the same protection of logins as at Epic. It SHALL tell the risk before, and that GOG sends advertising to those who claim.

#### Scenario: A giveaway
- **WHEN** GOG gives away a game that the user does not have
- **THEN** LootPanel claims it and notifies the user once it is there

#### Scenario: GOG refuses
- **WHEN** GOG does not let LootPanel claim
- **THEN** the user is told once and gets a link to the store

### Requirement: Always in sight
Each connected store SHALL say that it runs by itself, for which account and when it was checked last.

#### Scenario: The login ends
- **WHEN** a store no longer accepts the login
- **THEN** the store shows a button to log in again
