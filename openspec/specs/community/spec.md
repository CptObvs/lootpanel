# community Specification

## Purpose
Make collecting fun for a group of friends who share one server.

## Requirements

### Requirement: Levels that cannot be farmed
Games, drops, points, the daily chest and being there SHALL give experience, the casino and Gold Rush none. All of them SHALL only count up to a daily limit.

#### Scenario: Many streamers
- **WHEN** a user earns far more points in a day than others
- **THEN** only the first part of that day gives experience

#### Scenario: The first day of a games bot
- **WHEN** a new bot claims the games of the last months at once
- **THEN** three of them give experience

### Requirement: Leaderboard
All users SHALL see names, levels and loot of the others for 30 days and in total, but not their bots.

#### Scenario: Compare
- **WHEN** a user opens the leaderboard
- **THEN** it lists every user who has collected something, sortable by experience, games, drops and points

### Requirement: Chat
All users SHALL share one chat. Messages are deleted after 30 days.

#### Scenario: A new message
- **WHEN** someone writes a message
- **THEN** everyone with the page open sees it at once

### Requirement: Hidden users
Users SHALL be able to hide from the leaderboard. They still see themselves.

#### Scenario: Hidden
- **WHEN** a user hides
- **THEN** the leaderboard of the others does not contain them

### Requirement: Experience for being there
Having the page open SHALL give a little experience, up to 10 a day, but no coins.

#### Scenario: Open all day
- **WHEN** the page is open for hours
- **THEN** the user gets 10 experience for that day

### Requirement: Goals that explain themselves
Every goal SHALL say what to do next and how far the user is. A help page SHALL explain what gives experience.

#### Scenario: An unclear goal
- **WHEN** a user opens the help next to the goals
- **THEN** it says for each goal how to reach it

### Requirement: Leaderboard by coins
The leaderboard SHALL show the coins of everybody and be sortable by them. Experience SHALL stay the default order.

#### Scenario: Who is the richest
- **WHEN** a user sorts by coins
- **THEN** places and crown follow the coins

### Requirement: Play together
The community page SHALL list up to five free games that at least two users own and that Steam lists with online co-op or online PvP, with the names of the owners. Users who are hidden or blocked SHALL NOT count. Bots and accounts are not named.

#### Scenario: Two users have the same game
- **WHEN** two visible users own a game that can be played together online
- **THEN** the card names the game and both users

#### Scenario: Nothing in common
- **WHEN** there is no such game
- **THEN** the card is not shown

### Requirement: Latest finds
The community page SHALL show up to five games that bots have claimed in the last seven days, with at most two for each user. Users who are hidden or blocked SHALL NOT be named.

#### Scenario: Somebody hides
- **WHEN** a user leaves the leaderboard
- **THEN** their name is gone from the list at once
