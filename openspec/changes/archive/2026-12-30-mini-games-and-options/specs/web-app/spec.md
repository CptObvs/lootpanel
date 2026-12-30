## ADDED Requirements

### Requirement: Notifications within reach
Every page SHALL link to the settings of the notifications and show whether this browser gets them. The page with the bots offers to turn them on until the user does so or closes the offer.

#### Scenario: Closed offer
- **WHEN** a user closes the offer
- **THEN** it does not come back in this browser

### Requirement: Rare settings are folded
Settings that few need SHALL be closed at first and tell how many of them were changed.

#### Scenario: A changed setting
- **WHEN** one of them differs from its default
- **THEN** the closed section says so
