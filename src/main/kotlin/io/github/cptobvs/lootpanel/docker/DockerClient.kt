package io.github.cptobvs.lootpanel.docker

import java.io.Closeable

class DockerException(message: String) : RuntimeException(message)

/**
 * The few Docker functions that bots need. All of them block and throw a [DockerException] on failure.
 * Versions of images that were replaced by a newer one are deleted once no container uses them.
 */
interface DockerClient {
    /** Version of the Docker daemon. */
    fun version(): String

    /** Names of the containers of all bots, running or not, including those that do not exist any more. */
    fun containerNames(): Set<String>

    /** What building LootPanel has left behind to speed up the next build. */
    fun buildCacheBytes(): Long

    fun deleteBuildCache()

    /** Delete the versions of LootPanel that an update has replaced. */
    fun deleteOldPanelImages()

    /** The downloaded version of an image, null if there is none. */
    fun findImage(image: String): LocalImage?

    /** Download the newest version. */
    fun pull(image: String)

    /** Write the files of a bot and start its container in the background, replacing one with the same name. */
    fun run(spec: ContainerSpec)

    /** Stop a container but keep it, so that its output stays readable. Empties the cache of its browsers. */
    fun stop(name: String)

    /** Kill and delete a container, if there is one. */
    fun remove(name: String)

    /** Delete everything that the bot with this container has stored. */
    fun deleteFolder(name: String)

    /** Keep what the bot has stored for a while, in case it is needed after all. It comes back with the bot. */
    fun setFolderAside(name: String)

    /** Delete what was set aside long ago. */
    fun deleteOldFolders()

    /** Size of everything that was set aside. */
    fun setAsideBytes(): Long

    /** Size of everything that the bot has stored. */
    fun folderSize(name: String): Long

    /** The list of claimed drops in the folder of a drops miner, whose files nobody else can read. */
    fun readDropHistory(name: String): String?

    /** The states of those containers that exist, by name. */
    fun inspect(names: Collection<String>): Map<String, ContainerState>

    /** The usage of running containers, by name. */
    fun stats(names: Collection<String>): Map<String, ContainerStats>

    /** The container's output, empty if there is no container. Has to be closed. */
    fun logs(name: String, tail: Int?, follow: Boolean): ContainerLog
}

interface ContainerLog : Closeable {
    val lines: Sequence<String>
}
