package io.github.cptobvs.lootpanel.docker

import java.time.Instant

/** @property revision commit that the image was built from, if its labels tell */
data class LocalImage(val id: String, val builtAt: Instant, val revision: String?, val sizeBytes: Long = 0)
