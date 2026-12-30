## MODIFIED Requirements

### Requirement: Codes are not lost
Codes, for example from Prime Gaming, SHALL stay in the list until the owner marks them as redeemed. The owner SHALL be reminded once of each code that is still open after three days.

#### Scenario: A code arrives
- **WHEN** the bot receives a code for another store
- **THEN** the panel shows the code and where to redeem it

#### Scenario: A forgotten code
- **WHEN** a code is not marked as redeemed after three days
- **THEN** the owner gets one notification that names the game

## ADDED Requirements

### Requirement: The login browser works like that of the bot
The browser for logins SHALL offer the same abilities as the one the bot claims with, and SHALL NOT pretend to be another device.

#### Scenario: A server without a graphics card
- **WHEN** a store checks the login with a captcha that needs WebGL
- **THEN** WebGL is available
