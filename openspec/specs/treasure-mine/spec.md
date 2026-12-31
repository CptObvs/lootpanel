# treasure-mine Specification

## Purpose

“Gold Rush”, a small incremental game that runs along with the bots and brings a few coins.

## Requirements

### Requirement: Dig for treasure
Users SHALL open chests by hitting them, buy tools and helpers for gold, and dig deeper. The server SHALL count and limit the hits.

#### Scenario: Away
- **WHEN** a user comes back after some hours
- **THEN** the helpers have worked for up to four hours, and the user learns how much gold they found

#### Scenario: Running bots
- **WHEN** a user has running bots
- **THEN** the helpers are faster, for up to five bots

### Requirement: Coins by the hour
The mine SHALL bring 3 coins an hour, and 1 more for each vault that the user has ever opened. They SHALL wait for the user for up to 24 hours. The gold of the mine SHALL NOT be exchangeable for coins.

#### Scenario: Two vaults
- **WHEN** a user has opened the vaults 10 and 20
- **THEN** the mine brings 5 coins an hour, also after moving on

#### Scenario: Away for days
- **WHEN** a user comes back after three days
- **THEN** they get the coins of 24 hours

### Requirement: Playable without a connection
Without a connection, users SHALL be able to go on digging. Hits and helpers SHALL count once the connection is back, within the usual limits. Buying needs a connection.

#### Scenario: In a tunnel
- **WHEN** a user hits chests without a connection and it comes back
- **THEN** the server counts the hits of the last hour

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
