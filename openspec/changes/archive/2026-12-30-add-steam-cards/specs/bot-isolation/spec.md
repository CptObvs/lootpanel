## ADDED Requirements

### Requirement: Encrypted Steam login
The login that a Steam bot keeps SHALL be encrypted with a key that is not in its folder.

#### Scenario: Somebody copies the folder
- **WHEN** the folder of a Steam bot gets into other hands
- **THEN** its login cannot be used without the secret of the server
