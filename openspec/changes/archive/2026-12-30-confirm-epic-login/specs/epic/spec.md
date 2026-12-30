## ADDED Requirements

### Requirement: Log in by confirming
Users SHALL connect an Epic account by logging in at Epic and confirming, without copying anything. LootPanel SHALL say that Epic may show another name.

#### Scenario: Confirmed
- **WHEN** the user has confirmed at Epic and comes back
- **THEN** the account is connected and the dialog closes

#### Scenario: Too late
- **WHEN** the login has ended before the user confirms
- **THEN** LootPanel says so and offers a new one

#### Scenario: Epic refuses this way
- **WHEN** Epic does not start such a login
- **THEN** the user logs in and pastes the address of the page afterwards
