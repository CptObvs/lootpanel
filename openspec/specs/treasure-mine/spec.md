# treasure-mine Specification

## Purpose

A small incremental game that runs along with the bots and pays a few coins.

## Requirements

### Requirement: Dig for treasure
Users SHALL open chests by hitting them, buy tools and helpers for gold, and dig deeper. The server SHALL count and limit the hits.

#### Scenario: Away
- **WHEN** a user comes back after some hours
- **THEN** the helpers have worked for up to four hours, and the user learns how much gold they found

#### Scenario: Running bots
- **WHEN** a user has running bots
- **THEN** the helpers are faster, for up to five bots

### Requirement: Coins from chests
Each opened chest SHALL pay one coin, up to 20 a day. The gold of the mine SHALL NOT be exchangeable for coins.

#### Scenario: More than 20 chests
- **WHEN** a user opens the 21st chest of a day
- **THEN** it brings gold but no coin

### Requirement: Move on
From chest 25 on, users SHALL be able to start over in a new mine for stars, which buy lasting improvements.

#### Scenario: A new mine
- **WHEN** a user confirms to move on
- **THEN** gold, tools and helpers are gone, and stars and improvements stay
