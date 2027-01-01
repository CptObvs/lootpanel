## ADDED Requirements

### Requirement: No login is asked for twice
The bot SHALL leave out a store in its browser when nobody has finished its login, until the owner tries again.

#### Scenario: The next search
- **WHEN** nobody has logged in to a store during a search
- **THEN** the next search does not open its login page, and the panel still asks for the login
