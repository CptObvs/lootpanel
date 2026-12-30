## ADDED Requirements

### Requirement: Skill tree
Stars SHALL buy skills in four branches, each of which opens the next one. Skills SHALL stay in every later mine.

#### Scenario: A locked skill
- **WHEN** the skill before it is missing
- **THEN** it cannot be bought and says what it needs

### Requirement: Vaults and rewards
Every tenth chest SHALL be a vault that brings stars the first time. Some chests SHALL give a reward outside of the game once, some of which cannot be bought.

#### Scenario: The same chest again
- **WHEN** a user reaches a rewarded chest in a later mine
- **THEN** the reward is not given again

### Requirement: Shared shaft
All users SHALL dig one shaft together. Every opened chest counts one metre, as does every coin given. Everybody who has helped with a finished layer SHALL get coins and a star.

#### Scenario: A layer is finished
- **WHEN** a helper opens the game after the layer was finished
- **THEN** they get their reward once
