# web-app Specification

## Purpose
What every page of the web app has in common, on every device.

## Requirements

### Requirement: Works everywhere
Every page SHALL work on a phone and on a desktop, in light and dark, in German and English.

#### Scenario: A phone
- **WHEN** a table is opened at 390 pixels
- **THEN** it is shown as a list without scrolling sideways

### Requirement: One next step
A page SHALL highlight at most one next step, and say in one short sentence what is missing.

#### Scenario: A login is missing
- **WHEN** a bot needs a login
- **THEN** its card shows this and a button for it

### Requirement: Choices are remembered
Views, language and theme SHALL be remembered on the device.

#### Scenario: List or cards
- **WHEN** a user switches to the list
- **THEN** the list is shown at the next visit

### Requirement: One switch per bot
Every bot SHALL have one switch that shows whether it is on, and its status in words next to it.

#### Scenario: Waiting for drops
- **WHEN** a bot is stopped only until there are drops
- **THEN** its switch is on and its status says what it waits for

#### Scenario: A bot needs its user
- **WHEN** a running bot needs a login
- **THEN** its status says so and it is listed first

### Requirement: Removing can be undone
Removing a streamer or a game SHALL be possible without a question, and SHALL offer to undo it.

#### Scenario: The wrong game
- **WHEN** a user removes a game and chooses undo
- **THEN** the game is back in its place, and other changes made meanwhile are kept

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

### Requirement: Projects are named
The page of a bot SHALL link the open source project that it runs.

#### Scenario: A running bot
- **WHEN** a user opens the page of a bot
- **THEN** its project is linked at the top, without opening anything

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

### Requirement: Landing page on request
With the public address set, the panel SHALL introduce itself to visitors in English and German, and search engines may list these two pages. Without it, search engines SHALL be told to leave the panel alone.

#### Scenario: A stranger
- **WHEN** a visitor without a login opens the address
- **THEN** they see examples, the risks and a way to ask for access

#### Scenario: Somebody with an account
- **WHEN** a user with a login on this device opens the address
- **THEN** they get to their start page at once

### Requirement: Installable app
Phones and desktops SHALL be able to install LootPanel as an app. It SHALL also start without a connection and then offer Gold Rush. This needs HTTPS.

#### Scenario: Start without a connection
- **WHEN** a user who is logged in opens the app offline
- **THEN** Gold Rush opens and a sign says that they are offline

#### Scenario: Another page
- **WHEN** a user opens another page offline
- **THEN** it says that it needs a connection, and opens by itself once there is one

#### Scenario: A new version
- **WHEN** the app starts with a connection after an update
- **THEN** it shows the new version

### Requirement: One pinned bot
Users SHALL be able to pin one bot, which is listed first.

#### Scenario: Another bot
- **WHEN** a user pins a second bot
- **THEN** the first one is no longer pinned

### Requirement: Unpack new games
The page of the bots SHALL offer games that were claimed since the last visit in a chest to open, once.

#### Scenario: New games
- **WHEN** a bot has claimed games since the last visit
- **THEN** the user can open the chest and see them

### Requirement: Roulette on phones
The strip with the numbers SHALL stay in sight while the user scrolls to the fields.

#### Scenario: Betting further down
- **WHEN** a user scrolls down to bet
- **THEN** strip, countdown and result stay at the top

### Requirement: Found by search engines
With the public address set, the panel SHALL offer a sitemap with its landing pages and name it in `robots.txt`.

#### Scenario: A search engine
- **WHEN** a search engine reads `robots.txt`
- **THEN** it finds the landing pages in both languages

### Requirement: Bots at a glance
The list of bots SHALL show for a running Twitch bot whom it watches and how far its next drop is.

#### Scenario: A bot watches
- **WHEN** a Twitch bot watches somebody who has drops
- **THEN** its row shows the names and a bar for the next drop
