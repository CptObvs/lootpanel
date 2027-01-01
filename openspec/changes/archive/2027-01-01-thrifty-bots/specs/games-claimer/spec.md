## MODIFIED Requirements

### Requirement: One bot for all stores
One bot SHALL claim from all stores its owner chose, with one switch, one place for the logins and one list. In its browser it looks at each start and then every few hours or once a day at a fixed time, and admins set the shortest interval. Where LootPanel claims itself, it looks every few minutes.

#### Scenario: A daily time
- **WHEN** the owner chooses 18:00
- **THEN** the browser of the bot claims every day at 18:00

#### Scenario: No store needs the browser
- **WHEN** the owner has only chosen stores where LootPanel claims itself
- **THEN** the bot works without a container

## ADDED Requirements

### Requirement: No memory for waiting
The container of the bot SHALL only exist while it searches or waits for its owner. The panel SHALL show when the next search is and offer one right now.

#### Scenario: The search is over
- **WHEN** the bot has visited all stores
- **THEN** its container stops and comes back for the next search
