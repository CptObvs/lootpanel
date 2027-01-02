# coins Specification

## Purpose
Give collecting a use: coins for running bots, rewards for coins, and games of chance just for fun.

## Requirements

### Requirement: Coins for running bots
Every hour a running or waiting bot SHALL earn its owner coins, a bot that only runs when it pays off twice as many. Bots that wait for a login earn nothing. At most five bots per user count. Nobody SHALL be able to buy coins or cash them out.

#### Scenario: A thrifty bot
- **WHEN** a bot waits for drops or for a stream
- **THEN** it earns more than one that always runs

#### Scenario: A new account
- **WHEN** somebody registers with an invite code
- **THEN** the account starts without coins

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

### Requirement: One roulette table
All users SHALL play roulette at one table and see the bets of the others. The first bet SHALL start one minute, after which the numbers roll by themselves.

#### Scenario: Nobody wants to wait
- **WHEN** everybody who has bet is ready
- **THEN** the numbers roll at once

#### Scenario: Changed mind
- **WHEN** a user takes back the bet before the numbers roll
- **THEN** the coins are back

### Requirement: One blackjack table
All users SHALL play blackjack at one table against the same dealer, up to six at a time. Whoever does not move for 30 seconds stands. A bet during a round SHALL count for the next one.

#### Scenario: Playing alone
- **WHEN** a user bets and nobody else plays or has just played
- **THEN** the cards are dealt at once

#### Scenario: The next round
- **WHEN** a user bets and others from the last round have not bet yet
- **THEN** they have twelve seconds to join

#### Scenario: Full table
- **WHEN** a seventh user bets
- **THEN** the bet is refused and nothing is lost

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

### Requirement: Bets within the balance
The casino SHALL only offer bets that the user can pay, up to 5,000 coins.

#### Scenario: Few coins
- **WHEN** a user has 30 coins
- **THEN** chips worth more cannot be chosen

### Requirement: Badge for a day
Users SHALL be able to buy a badge from a fixed list that stands next to their name for one day.

#### Scenario: The day is over
- **WHEN** 24 hours have passed
- **THEN** the badge is gone

### Requirement: Keys linked to their game
Whoever types in a key SHALL be able to search for the game at Steam and GOG and choose it. The shop SHALL then show its picture, its store and a link to its page. If nobody chooses a game, LootPanel SHALL link the one with exactly the same name, also for codes from a bot. Buyers SHALL keep the link next to the key. Any other name SHALL be possible without a link. Only pages of games at these stores can be linked.

#### Scenario: A game is chosen
- **WHEN** a user types “warbreeds” and chooses the game at GOG
- **THEN** the shop links the key to that page

#### Scenario: A code from a bot
- **WHEN** a user gives away a code whose game exists at Steam or GOG
- **THEN** the shop links it within a few minutes

#### Scenario: Another link
- **WHEN** a request contains any other address
- **THEN** it is refused

#### Scenario: A store does not answer
- **WHEN** the search fails
- **THEN** the key can be offered without a link

### Requirement: Reactions at the tables
At both tables, users SHALL be able to show the others one of a few pictures. Nothing of it is saved.

#### Scenario: A heart
- **WHEN** a user sends a heart
- **THEN** everybody at the table sees it with their name for a moment

### Requirement: Split a pair
Users SHALL be able to split two cards of equal value once, for a second bet. Each hand is played and paid on its own.

#### Scenario: Two hands
- **WHEN** a user splits
- **THEN** both hands get another card, and the first one is played first

### Requirement: Shared pot
A part of every lost blackjack bet SHALL go into a pot. A blackjack among at least two players SHALL pay it out to everybody in the round, by their bets.

#### Scenario: Somebody has a blackjack
- **WHEN** one of several players has a blackjack
- **THEN** all of them get their share, and the pot is empty

#### Scenario: Playing alone
- **WHEN** a user has a blackjack and plays alone
- **THEN** the pot stays
