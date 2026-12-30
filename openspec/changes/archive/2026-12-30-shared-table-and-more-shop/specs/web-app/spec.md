## MODIFIED Requirements

### Requirement: Free games of all stores
The page of the Games Claimer SHALL list the games, and separately the DLCs and extras, that stores give away right now, and link GamerPower as the source.

#### Scenario: A free game
- **WHEN** a user opens the list
- **THEN** each game has its store, its end if known and a link to claim it

#### Scenario: Something for a while only
- **WHEN** GamerPower lists a playtest or a beta
- **THEN** it is left out

#### Scenario: The source does not answer
- **WHEN** GamerPower has never answered
- **THEN** the list is hidden and the page works as usual

## ADDED Requirements

### Requirement: A new bot is chosen by what it does
The dialog for a new bot SHALL say of each bot who picks the streamers and what it collects. Its size and that of its options SHALL stay the same while choosing.

#### Scenario: Two bots for Twitch
- **WHEN** a user chooses Twitch
- **THEN** one bot says that the user picks the streamers, the other that it finds them itself

### Requirement: Version in sight
Every page SHALL show the installed version and link its release notes.

#### Scenario: Which version is this
- **WHEN** a user looks at the end of the navigation, or of the page on a phone
- **THEN** the version is there
