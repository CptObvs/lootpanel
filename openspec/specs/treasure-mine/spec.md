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

### Requirement: Skill tree
Stars SHALL buy skills in four branches, each of which opens the next one. Skills SHALL stay in every later mine.

#### Scenario: A locked skill
- **WHEN** the skill before it is missing
- **THEN** it cannot be bought and says what it needs

### Requirement: Vaults and rewards
Every tenth chest SHALL be a vault that brings stars the first time. Some chests SHALL give a reward outside of the game once, some of which cannot be bought.

#### Scenario: The same chest again
- **WHEN** a user reaches a rewarded chest in a later mine
- **THEN** the reward is not given again

### Requirement: Shared shaft
All users SHALL dig one shaft together. Every opened chest counts one metre, as does every coin given. Everybody who has helped with a finished layer SHALL get coins and a star.

#### Scenario: A layer is finished
- **WHEN** a helper opens the game after the layer was finished
- **THEN** they get their reward once
