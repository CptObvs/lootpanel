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
