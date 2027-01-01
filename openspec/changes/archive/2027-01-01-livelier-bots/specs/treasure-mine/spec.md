## ADDED Requirements

### Requirement: Talents
Every kind of helper SHALL have a talent with five levels that is bought with gold and stays in every new mine.

#### Scenario: Teaching a helper
- **WHEN** the user has a helper and enough gold
- **THEN** its talent rises by a level

#### Scenario: Nobody hired
- **WHEN** the user has no helper of that kind
- **THEN** its talent cannot be bought

### Requirement: Full team
All helpers SHALL work 1.5 times as fast for each step of 1, 10, 25, 50 and 100 helpers of every kind.

#### Scenario: One kind is missing
- **WHEN** one kind has fewer helpers than the next step
- **THEN** the step is not reached, and the shop shows which ones are missing

### Requirement: Hired helpers are always shown
The shop SHALL show every helper up to the last hired kind, and the next one.

#### Scenario: Gaps after moving on
- **WHEN** only some kinds have come along to a new mine
- **THEN** the shop shows those in between as well
