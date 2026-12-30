# bot-isolation Specification

## Purpose
Third-party bots must not reach the server, the panel or each other.

## Requirements

### Requirement: Only the guard uses Docker
Only the guard SHALL have access to Docker. It has no network and checks image, name, folder and port of every request itself.

#### Scenario: A foreign image
- **WHEN** the API asks for a container with an image that is not configured
- **THEN** the guard refuses

### Requirement: Every bot on its own
Every bot SHALL have its own network and a limit for processes, and run without root. Memory is limited unless the admins turn that off. The Twitch drops bot is the one exception for root, decided by the guard.

#### Scenario: Bots cannot talk
- **WHEN** one bot connects to the address of another bot
- **THEN** the connection fails

### Requirement: Web UIs on another address
The web UIs of the bots SHALL only be reachable at their own port, so that their scripts cannot read the login of the panel.

#### Scenario: The wrong address
- **WHEN** a web UI is requested at the address of the panel
- **THEN** the request is refused

### Requirement: Bot output is untrusted
Files and output of the bots SHALL be read with a size limit and without following links.

#### Scenario: A link in the folder
- **WHEN** a bot replaces a file with a link to another file
- **THEN** LootPanel does not read it

### Requirement: Encrypted Steam login
The login that a Steam bot keeps SHALL be encrypted with a key that is not in its folder.

#### Scenario: Somebody copies the folder
- **WHEN** the folder of a Steam bot gets into other hands
- **THEN** its login cannot be used without the secret of the server
