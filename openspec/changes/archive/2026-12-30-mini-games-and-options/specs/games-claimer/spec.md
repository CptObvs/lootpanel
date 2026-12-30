## ADDED Requirements

### Requirement: No messages of its own
The bot SHALL NOT send messages itself. LootPanel reports logins, captchas and new games the way its user has chosen.

#### Scenario: A login is due
- **WHEN** a store waits for a login
- **THEN** the owner gets one message, not two
