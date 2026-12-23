package io.github.cptobvs.lootpanel.storage

/** What takes up space on the server's disk. */
interface StorageService {
    fun usage(): StorageResponse

    /**
     * Delete the containers of bots that do not exist any more, and Docker's build cache.
     * Their folders are only set aside for a while, because they contain logins.
     */
    fun cleanUp()

    /** Delete the folders that were set aside long ago. */
    fun deleteOldFolders()
}

data class StorageResponse(
    val images: List<ImageSize>,
    val bots: List<BotSize>,
    val leftovers: List<LeftoverSize>,
    /** Folders from earlier clean-ups, which are deleted after 30 days. */
    val setAsideBytes: Long,
    val buildCacheBytes: Long,
)

data class ImageSize(val name: String, val sizeBytes: Long)

data class BotSize(val instanceId: String, val sizeBytes: Long)

/** @property id the bot that has left them */
data class LeftoverSize(val id: String, val sizeBytes: Long)
