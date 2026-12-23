package io.github.cptobvs.lootpanel.storage

/** What takes up space on the server's disk. */
interface StorageService {
    fun usage(): StorageResponse

    /** Delete containers and folders of bots that do not exist any more, and Docker's build cache. */
    fun cleanUp()
}

data class StorageResponse(
    val images: List<ImageSize>,
    val bots: List<BotSize>,
    val leftovers: List<LeftoverSize>,
    val buildCacheBytes: Long,
)

data class ImageSize(val name: String, val sizeBytes: Long)

data class BotSize(val instanceId: String, val sizeBytes: Long)

/** @property id the bot that has left them */
data class LeftoverSize(val id: String, val sizeBytes: Long)
