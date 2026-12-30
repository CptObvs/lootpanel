## ADDED Requirements

### Requirement: Notifications by kind
Users SHALL be able to turn off each kind of notification, for browsers and Discord together. A notification in a browser SHALL open the page it is about.

#### Scenario: Only logins
- **WHEN** a user turns off everything except logins
- **THEN** new games are not reported any more, but a login that is due is

#### Scenario: A click
- **WHEN** a user clicks a notification about a bot
- **THEN** the page of this bot opens, also in a LootPanel that is already open
