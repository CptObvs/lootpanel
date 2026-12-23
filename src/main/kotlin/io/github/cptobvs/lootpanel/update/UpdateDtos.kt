package io.github.cptobvs.lootpanel.update

import java.time.Instant

data class NewCommit(val sha: String, val message: String, val committedAt: Instant, val url: String)

/** @property commit the installed version, null if it was not installed with install.sh */
data class ComponentStatus(
    val name: String,
    val commit: String?,
    val newCommits: List<NewCommit> = emptyList(),
    val error: String? = null,
)

/** @property builtAt null if the image was not downloaded yet */
data class ImageStatus(
    val minerType: String,
    val name: String,
    val image: String,
    val builtAt: Instant?,
    val outdatedBots: Int,
    val error: String?,
)

/** @property checkedAt null if there was no check since the backend was started */
data class UpdatesResponse(
    val checkedAt: Instant?,
    val checking: Boolean,
    val components: List<ComponentStatus>,
    val images: List<ImageStatus>,
)
