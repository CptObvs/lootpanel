## MODIFIED Requirements

### Requirement: Rewards
Users SHALL be able to spend coins on keys and other rewards. Only the buyer sees a key. Keys typed in by users SHALL need the approval of an admin, codes their own bot has collected do not. Something free SHALL go to each user only once, and a code SHALL be passed on only once. Admins SHALL be able to refund a purchase.

#### Scenario: Two buyers, one key
- **WHEN** two users buy the last key at the same time
- **THEN** one gets it and the other keeps the coins

#### Scenario: A spare key
- **WHEN** a user offers a key and somebody buys it
- **THEN** the seller gets the coins and a notification

#### Scenario: A code from the own loot
- **WHEN** a user passes on a code that their Games Claimer has collected
- **THEN** it is in the shop at once, and the user can take it back until somebody has it

### Requirement: Roulette and blackjack
Users SHALL be able to play roulette and blackjack for coins against the server, which draws every number and card. The first visit SHALL say that these are games of chance and wait for a confirmation.

#### Scenario: A hidden card
- **WHEN** a round of blackjack is not over
- **THEN** the API does not contain the hidden card of the dealer

#### Scenario: Too few coins
- **WHEN** a bet is higher than the balance
- **THEN** nothing is played and nothing is lost

## ADDED Requirements

### Requirement: One roulette table
All users SHALL play roulette at one table and see the bets of the others. The first bet SHALL start one minute, after which the wheel turns by itself.

#### Scenario: Nobody wants to wait
- **WHEN** everybody who has bet is ready
- **THEN** the wheel turns at once

#### Scenario: Changed mind
- **WHEN** a user takes back the bet before the wheel turns
- **THEN** the coins are back

### Requirement: Perks
The shop SHALL offer perks for coins that change only things of the buyer or are just for show. Bots, invitations and experience SHALL NOT be for sale.

#### Scenario: A missed day
- **WHEN** a user with a streak shield misses a day at the chest
- **THEN** the shield is used up and the streak goes on

### Requirement: Coins from admins
Admins SHALL be able to give coins to a user. It is written to the log of the admins.

#### Scenario: A gift
- **WHEN** an admin gives 500 coins
- **THEN** the user has 500 more and sees where they come from
