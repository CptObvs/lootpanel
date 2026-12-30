package io.github.cptobvs.lootpanel.results

import io.github.cptobvs.lootpanel.bot.BotFiles
import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceWatcher
import org.springframework.stereotype.Component

/** Stores the drops that the script of the points miner (twitch-points.py) notes. */
@Component
class PointsDropsWatcher(private val files: BotFiles, private val recorder: DropRecorder) : InstanceWatcher {
    override val types = setOf(BotType.TWITCH_POINTS)

    override fun check(instance: Instance) {
        val history = files.readJson(instance.id, FILE) ?: return
        recorder.record(instance, history.claimedDrops().takeLast(MAX_COUNT))
    }

    private companion object {
        const val FILE = "drops.json"

        /** The script does not keep more either. */
        const val MAX_COUNT = 100
    }
}
