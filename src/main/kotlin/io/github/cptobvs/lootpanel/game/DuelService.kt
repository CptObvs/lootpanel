package io.github.cptobvs.lootpanel.game

/** Games of two users against each other. Nobody else can see them, not even admins. */
interface DuelService {
    /** The duels of a user and who else can be challenged. */
    fun overview(userId: String): GamesResponse

    /** The opponent plays first, which accepts the challenge. */
    fun challenge(userId: String, request: DuelRequest): DuelResponse

    fun dig(id: String, userId: String, cell: Int): DuelResponse

    fun sendBots(id: String, userId: String, bots: List<Int>): DuelResponse

    /** Nobody loses before the opponent has played. */
    fun giveUp(id: String, userId: String): DuelResponse

    /** Ends duels that nobody plays any more, and deletes old ones. */
    fun cleanUp()
}
