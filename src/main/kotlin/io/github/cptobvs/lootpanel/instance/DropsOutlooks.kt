package io.github.cptobvs.lootpanel.instance

import org.springframework.stereotype.Component

/**
 * A drops miner that has nothing to collect at the moment.
 *
 * @property chosen the games that it waits for
 * @property suggestions other games for which it would get drops now
 */
data class DropsOutlook(val chosen: List<String>, val suggestions: List<String>)

/** Only of running miners that have nothing to do. */
@Component
class DropsOutlooks : PerRun<DropsOutlook>()
