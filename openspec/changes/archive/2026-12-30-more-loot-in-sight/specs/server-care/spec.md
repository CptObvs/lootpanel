## MODIFIED Requirements

### Requirement: Notifications
Users SHALL choose whether they are told about failed bots, missing logins, new games and new drops, on their devices or by Discord. Drops of the bot that only collects drops are not reported.

#### Scenario: A bot fails for good
- **WHEN** the last restart of a bot failed
- **THEN** its owner is notified

#### Scenario: Old drops
- **WHEN** a bot tells about a drop that is known or older than a day
- **THEN** nobody is notified
