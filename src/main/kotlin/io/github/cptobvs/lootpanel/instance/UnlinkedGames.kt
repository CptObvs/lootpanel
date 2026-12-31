package io.github.cptobvs.lootpanel.instance

import org.springframework.stereotype.Component

/** Games that a running drops miner should watch, but whose account is not linked to Twitch. */
@Component
class UnlinkedGames : PerRun<List<String>>()
