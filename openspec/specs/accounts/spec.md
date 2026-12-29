# accounts Specification

## Purpose
Let invited or approved people in, and keep everyone else out.

## Requirements

### Requirement: Invitation or approval
A new user SHALL need an invitation code or the approval of an admin. Without a code, the registration becomes a request.

#### Scenario: No code
- **WHEN** someone registers without a code
- **THEN** they can only log in after an admin approved the request

#### Scenario: Too many requests
- **WHEN** a network sends more than ten requests a day
- **THEN** further requests are refused

### Requirement: Forgotten passwords
A user SHALL be able to ask for a new password without logging in. The answer SHALL NOT reveal whether the name exists.

#### Scenario: Unknown name
- **WHEN** someone asks for the password of a name that does not exist
- **THEN** the answer is the same as for an existing one

### Requirement: Old logins end
Changing the password or restoring a backup SHALL end the logins of those users. A blocked user is refused while the block lasts. Both include open web UIs of their bots within 20 seconds.

#### Scenario: A user is blocked
- **WHEN** an admin blocks a user
- **THEN** the next request of that user is refused

### Requirement: Rights, not roles
What someone may do SHALL depend on the permissions of their role.

#### Scenario: A normal user
- **WHEN** a user without the right to manage the server opens the admin area
- **THEN** the request is refused

### Requirement: Scanners are banned
An address that asks the API for unknown paths again and again SHALL be banned for a while.

#### Scenario: Five unknown paths
- **WHEN** an address requests five unknown paths of the API within a minute
- **THEN** it is banned for an hour
