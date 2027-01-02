# treasure-mine Specification

## Purpose

“Gold Rush”, a small incremental game that runs along with the bots and brings a few coins.

## Requirements

### Requirement: Dig for treasure
Users SHALL break things by hitting them, buy tools and helpers for gold, and dig deeper through six worlds, which then start again and get harder. The server SHALL count and limit the hits.

#### Scenario: Away
- **WHEN** a user comes back after some hours
- **THEN** the helpers have worked for up to four hours, and the user learns how much gold they found

#### Scenario: Running bots
- **WHEN** a user has running bots
- **THEN** the helpers are faster, for up to five bots

### Requirement: Playable without a connection
Without a connection, users SHALL be able to go on digging. Hits and helpers SHALL count once the connection is back, within the usual limits. Buying needs a connection.

#### Scenario: In a tunnel
- **WHEN** a user digs without a connection and it comes back
- **THEN** the server counts the hits of the last hour

### Requirement: Move on
From a certain depth, users SHALL be able to move on to a new mine for stars. Every new mine SHALL make hand and helpers stronger for good, and its exit is deeper than the last one. Users SHALL see before what they get and what stays behind.

#### Scenario: A new mine
- **WHEN** a user confirms to move on
- **THEN** gold and most helpers are gone, and the tool, some helpers, stars and skills stay

#### Scenario: The way back
- **WHEN** a user digs in the new mine
- **THEN** they reach the old depth in a fraction of the time

### Requirement: Skill tree
Stars SHALL buy skills in five branches, each of which opens the next one. Skills SHALL stay in every later mine.

#### Scenario: A locked skill
- **WHEN** the skill before it is missing
- **THEN** it cannot be bought and says what it needs

### Requirement: Shared shaft
All users SHALL dig one shaft together. Everything broken counts one metre, as does every coin given. Everybody who has helped with a finished layer SHALL get coins and a star.

#### Scenario: A layer is finished
- **WHEN** a helper opens the game after the layer was finished
- **THEN** they get their reward once

### Requirement: Bosses and rewards
Every tenth depth SHALL have a boss that brings stars the first time. Some depths SHALL give a reward outside of the game once, some of which cannot be bought.

#### Scenario: The same depth again
- **WHEN** a user reaches a rewarded depth in a later mine
- **THEN** the reward is not given again

### Requirement: Coins for finds
Every caught drop and every boss SHALL bring 10 coins, up to 100 a day. A skill raises the limit.

#### Scenario: Enough for today
- **WHEN** the limit is reached
- **THEN** drops and bosses still bring gold and stars, but no coins until the next day

### Requirement: Full steam
Every ten minutes, users with helpers SHALL be able to let them join in for some hits. A boss that falls makes it ready at once.

#### Scenario: Full steam
- **WHEN** a user starts it and hits
- **THEN** each of the next 50 hits also brings what the helpers do in some seconds

### Requirement: Coins that grow with the stars
The mine SHALL bring 4 coins an hour, and 3 more each time the stars a user has ever earned have about doubled. They SHALL wait for the user for up to 24 hours. The gold of the mine SHALL NOT be exchangeable for coins.

#### Scenario: Moving on
- **WHEN** a user moves on and gets stars
- **THEN** the mine brings more coins an hour from then on, also after the stars are spent

#### Scenario: Away for days
- **WHEN** a user comes back after three days
- **THEN** they get the coins of 24 hours

### Requirement: Talents
Every kind of helper SHALL have a talent with five levels, followed by ranks. Both are bought with gold and stay in every new mine.

#### Scenario: Teaching a helper
- **WHEN** the user has a helper and enough gold
- **THEN** its talent rises by a level

#### Scenario: Nobody hired
- **WHEN** the user has no helper of that kind
- **THEN** its talent cannot be bought

### Requirement: Full team
All helpers SHALL work 1.5 times as fast for each step of 1, 10, 25, 50 and 100 helpers of every kind, and for every 50 more.

#### Scenario: One kind is missing
- **WHEN** one kind has fewer helpers than the next step
- **THEN** the step is not reached, and the shop shows which ones are missing

### Requirement: Hired helpers are always shown
The shop SHALL show every helper up to the last hired kind, and the next one.

#### Scenario: Gaps after moving on
- **WHEN** only some kinds have come along to a new mine
- **THEN** the shop shows those in between as well

### Requirement: Dig together
While at least two users dig, everything SHALL count twice in the shared shaft, and each SHALL see at once what the others dig.

#### Scenario: Somebody joins
- **WHEN** a second user starts to dig
- **THEN** the shaft grows twice as fast, and both see it

### Requirement: Worlds are recognised
Every world SHALL have its own picture. The journey SHALL show all worlds as a map with the place of the user. Worlds that were not reached yet stay dark.

#### Scenario: A new world
- **WHEN** a user beats the boss of a world
- **THEN** the picture changes, and the map marks the next world as their place

### Requirement: Best buy
The shop SHALL show how much faster each helper would make the team, and mark the one that brings the most for its gold.

#### Scenario: Several helpers
- **WHEN** a user can choose between several kinds of helpers
- **THEN** exactly one of them is marked

### Requirement: Chests with relics
Every boss SHALL leave a chest with a relic. Each level of a relic SHALL make something stronger for good. Golden chests bring five levels at once.

#### Scenario: Several chests
- **WHEN** a user opens all chests at once
- **THEN** they see which relics have gained how many levels

#### Scenario: No chest
- **WHEN** there is no chest left
- **THEN** nothing can be opened

### Requirement: Goals
Users SHALL have goals with several steps. Each step SHALL bring coins and make everything stronger for good. The closest one is always shown.

#### Scenario: A goal is reached
- **WHEN** a user takes the reward
- **THEN** they get its coins once, and the next step starts

### Requirement: Endless growth
Ranks of helpers and levels of the last tool SHALL have no end, and each doubles the strength.

#### Scenario: All talents learned
- **WHEN** a helper has all levels of its talent
- **THEN** the next rank can be bought for it

### Requirement: Hire many at once
Users SHALL be able to hire as many helpers as their gold is enough for with one click.

#### Scenario: Max
- **WHEN** a user chooses “Max”
- **THEN** the shop shows how many helpers they get and what they cost
