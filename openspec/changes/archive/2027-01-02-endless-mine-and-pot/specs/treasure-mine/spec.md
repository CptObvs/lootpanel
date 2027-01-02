## ADDED Requirements

### Requirement: Chests with relics
Every boss SHALL leave a chest with a relic. Each level of a relic SHALL make something stronger for good. Golden chests bring five levels at once.

#### Scenario: Several chests
- **WHEN** a user opens all chests at once
- **THEN** they see which relics have gained how many levels

#### Scenario: No chest
- **WHEN** there is no chest left
- **THEN** nothing can be opened

### Requirement: Goals
Users SHALL have goals with several steps. Each step SHALL bring coins and make everything stronger for good. The closest one is always shown.

#### Scenario: A goal is reached
- **WHEN** a user takes the reward
- **THEN** they get its coins once, and the next step starts

### Requirement: Endless growth
Ranks of helpers and levels of the last tool SHALL have no end, and each doubles the strength.

#### Scenario: All talents learned
- **WHEN** a helper has all levels of its talent
- **THEN** the next rank can be bought for it

### Requirement: Hire many at once
Users SHALL be able to hire as many helpers as their gold is enough for with one click.

#### Scenario: Max
- **WHEN** a user chooses “Max”
- **THEN** the shop shows how many helpers they get and what they cost

## MODIFIED Requirements

### Requirement: Talents
Every kind of helper SHALL have a talent with five levels, followed by ranks. Both are bought with gold and stay in every new mine.

#### Scenario: Teaching a helper
- **WHEN** the user has a helper and enough gold
- **THEN** its talent rises by a level

#### Scenario: Nobody hired
- **WHEN** the user has no helper of that kind
- **THEN** its talent cannot be bought

### Requirement: Full team
All helpers SHALL work 1.5 times as fast for each step of 1, 10, 25, 50 and 100 helpers of every kind, and for every 50 more.

#### Scenario: One kind is missing
- **WHEN** one kind has fewer helpers than the next step
- **THEN** the step is not reached, and the shop shows which ones are missing
