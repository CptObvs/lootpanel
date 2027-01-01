## ADDED Requirements

### Requirement: Memory is not used up
No bot SHALL start when the server has too little memory left for it.

#### Scenario: A full server
- **WHEN** a user starts a bot and the memory is nearly used up
- **THEN** the panel says so, and the running bots are not disturbed
