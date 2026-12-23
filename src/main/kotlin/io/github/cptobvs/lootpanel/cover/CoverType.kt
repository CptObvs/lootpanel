package io.github.cptobvs.lootpanel.cover

import org.springframework.http.MediaType

/** The formats that stores use, with the bytes that their files contain at the beginning. */
enum class CoverType(val mediaType: MediaType, private val offset: Int, private val signature: String) {
    JPEG(MediaType.IMAGE_JPEG, 0, "\u00FF\u00D8\u00FF"),
    PNG(MediaType.IMAGE_PNG, 0, "\u0089PNG"),
    WEBP(MediaType("image", "webp"), 8, "WEBP"),
    ;

    companion object {
        /** Null for everything else, which must not reach a browser. */
        fun of(content: ByteArray): CoverType? = entries.find {
            val end = it.offset + it.signature.length
            content.size >= end && String(content, it.offset, it.signature.length, Charsets.ISO_8859_1) == it.signature
        }
    }
}
