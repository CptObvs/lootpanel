package io.github.cptobvs.lootpanel.game

/** The lock of the day, see [Lock]. */
interface LockService {
    fun today(userId: String): LockResponse

    fun guess(userId: String, request: GuessRequest): LockResponse

    /** Deletes locks after 30 days. */
    fun deleteOld()
}
