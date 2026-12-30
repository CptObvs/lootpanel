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
Users SHALL be able to spend coins on keys and other rewards. Only the buyer sees a key. Rewards offered by users SHALL need the approval of an admin, and admins SHALL be able to refund a purchase.

#### Scenario: Two buyers, one key
- **WHEN** two users buy the last key at the same time
- **THEN** one gets it and the other keeps the coins

#### Scenario: A spare key
- **WHEN** a user offers a key and somebody buys it
- **THEN** the seller gets the coins and a notification

### Requirement: Roulette and blackjack
Users SHALL be able to play roulette and blackjack for coins against the server. The first visit SHALL say that these are games of chance and wait for a confirmation.

#### Scenario: A hidden card
- **WHEN** a round of blackjack is not over
- **THEN** the API does not contain the hidden card of the dealer

#### Scenario: Too few coins
- **WHEN** a bet is higher than the balance
- **THEN** nothing is played and nothing is lost
