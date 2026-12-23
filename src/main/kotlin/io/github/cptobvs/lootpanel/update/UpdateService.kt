package io.github.cptobvs.lootpanel.update

/** Looks for new versions of LootPanel and of the bots' images. */
interface UpdateService {
    fun status(): UpdatesResponse

    /** Start a check in the background, unless one is running. */
    fun startCheck()

    /** Restart all running bots that use an older image than the downloaded one. */
    fun restartOutdatedBots()
}
