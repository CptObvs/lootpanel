package io.github.cptobvs.lootpanel.cover

import io.github.cptobvs.lootpanel.bot.GameStore

/** Pictures of games. Visitors get them from here, so their browsers do not contact the stores. */
interface CoverService {
    /** Path of the game's picture. It is only looked for when somebody asks for it. */
    fun pathFor(game: CoverRequest): String

    /** Null if there is no picture. The first call for a game may take some seconds. */
    fun find(id: String): Cover?
}

data class CoverRequest(val store: GameStore, val title: String, val url: String?)

class Cover(val content: ByteArray, val type: CoverType)
