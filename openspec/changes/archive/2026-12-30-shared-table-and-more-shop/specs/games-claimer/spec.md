## MODIFIED Requirements

### Requirement: Captchas are solved by people
LootPanel SHALL NOT solve captchas by itself, it asks the owner. The bot SHALL NOT open Epic in its browser, because nearly every visit there ends at a captcha.

#### Scenario: A store asks for a captcha
- **WHEN** the bot meets a captcha while claiming
- **THEN** the panel offers to solve it by hand

#### Scenario: Epic is not connected
- **WHEN** Epic is chosen but no account is connected
- **THEN** the bot leaves Epic out and the panel asks for the login

## ADDED Requirements

### Requirement: Stores to choose from
The panel SHALL offer Epic, Prime Gaming, GOG and Steam. A store that was chosen earlier stays.

#### Scenario: An older choice
- **WHEN** a bot still claims at another store
- **THEN** that store is listed until the owner removes it
