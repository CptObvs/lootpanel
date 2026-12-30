## ADDED Requirements

### Requirement: Landing page on request
With the public address set, the panel SHALL introduce itself to visitors in English and German, and search engines may list these two pages. Without it, search engines SHALL be told to leave the panel alone.

#### Scenario: A stranger
- **WHEN** a visitor without a login opens the address
- **THEN** they see examples, the risks and a way to ask for access

#### Scenario: Somebody with an account
- **WHEN** a user with a login on this device opens the address
- **THEN** they get to their start page at once

### Requirement: One pinned bot
Users SHALL be able to pin one bot, which is listed first.

#### Scenario: Another bot
- **WHEN** a user pins a second bot
- **THEN** the first one is no longer pinned
