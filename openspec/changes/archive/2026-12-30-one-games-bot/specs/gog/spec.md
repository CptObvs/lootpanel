## RENAMED Requirements

- FROM: `### Requirement: GOG without a bot`
- TO: `### Requirement: GOG without a browser`

## MODIFIED Requirements

### Requirement: GOG without a browser
LootPanel SHALL claim the giveaways of GOG for every games bot with a connected account, while the bot is on, with the same protection of logins as at Epic. It SHALL tell the risk before, and that GOG sends advertising to those who claim.

#### Scenario: A giveaway
- **WHEN** GOG gives away a game that the user does not have
- **THEN** LootPanel claims it and notifies the user once it is there

#### Scenario: GOG refuses
- **WHEN** GOG does not let LootPanel claim
- **THEN** the user is told once and gets a link to the store

## REMOVED Requirements

### Requirement: Always in sight
**Reason**: The store is part of the games bot, which shows its logins and games.
**Migration**: None.
