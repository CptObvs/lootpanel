package io.github.cptobvs.lootpanel.shop

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.bot.GameStore
import io.github.cptobvs.lootpanel.common.NamedValue
import io.github.cptobvs.lootpanel.user.Flair
import io.github.cptobvs.lootpanel.user.NameColor
import io.github.cptobvs.lootpanel.user.UserBadge
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.time.Instant

const val MAX_TITLE = 100
private const val MAX_NOTE = 300
private const val MAX_URL = 300
private const val MAX_CONTENT = 500
private const val MAX_ITEMS = 200
private const val MAX_PRICE = 1_000_000L
private const val MAX_MESSAGE = 300

/** Helps somewhere in the panel, once per purchase. */
enum class ShopExtra(
    @get:JsonValue override val value: String,
    val price: Long,
) : NamedValue {
    /** Saves the streak of daily chests when a day is missing. */
    STREAK_SHIELD("streak_shield", 150),

    /** Gold for the mine. */
    GOLD_VEIN("gold_vein", 100),

    /** A message in the chat that also runs across every page for a while. */
    MEGAPHONE("megaphone", 200),

    /** A word next to the name for one day. */
    BADGE("badge", 80),
}

/**
 * @property sellerId the user who offers it, null for the admins
 * @property approved whether an admin has let the offer of a user into the shop
 * @property stock how many are left
 * @property url the page of the game, chosen by the seller or found by [ShopLinks]
 */
data class Reward(
    val id: String,
    val title: String,
    val note: String,
    val price: Long,
    val sellerId: String?,
    val sellerName: String?,
    val approved: Boolean,
    val stock: Int,
    val url: String?,
    val createdAt: Instant,
)

data class StoredPurchase(
    val id: String,
    val userId: String,
    val username: String,
    val sellerId: String?,
    val title: String,
    val content: String,
    val price: Long,
    val url: String?,
    val refunded: Boolean,
    val boughtAt: Instant,
)

/**
 * @property seller null for the admins
 * @property store where [url] leads
 */
data class RewardResponse(
    val id: String,
    val title: String,
    val note: String,
    val price: Long,
    val seller: String?,
    val mine: Boolean,
    val approved: Boolean,
    val stock: Int,
    val url: String?,
    val store: GameStore?,
    val coverUrl: String?,
)

/**
 * @property content the key or whatever the buyer gets
 * @property url the page of the game
 */
data class PurchaseResponse(
    val id: String,
    val title: String,
    val content: String,
    val price: Long,
    val url: String?,
    val refunded: Boolean,
    val boughtAt: Instant,
)

/** @property price null for what is only found in the mine, as with the colours */
data class FlairResponse(val flair: Flair, val price: Long?, val owned: Boolean)

data class NameColorResponse(val color: NameColor, val price: Long?, val owned: Boolean)

/** @property left how many are still there to be used, null for those that work at once */
data class ExtraResponse(val extra: ShopExtra, val price: Long, val left: Int?)

/**
 * @property rewards also those of the user that still wait for an admin
 * @property wearing the picture next to the name, null without one
 * @property nameColor null for the usual one
 */
data class ShopResponse(
    val coins: Long,
    val rewards: List<RewardResponse>,
    val purchases: List<PurchaseResponse>,
    val flairs: List<FlairResponse>,
    val wearing: Flair?,
    val nameColors: List<NameColorResponse>,
    val nameColor: NameColor?,
    val extras: List<ExtraResponse>,
)

/** What an admin may know: who bought what, but not the keys. */
data class AdminPurchaseResponse(
    val id: String,
    val username: String,
    val title: String,
    val price: Long,
    val refunded: Boolean,
    val boughtAt: Instant,
)

data class AdminShopResponse(val rewards: List<RewardResponse>, val purchases: List<AdminPurchaseResponse>)

data class RewardRequest(
    @field:NotBlank @field:Size(max = MAX_TITLE) val title: String,
    @field:Size(max = MAX_NOTE) val note: String,
    @field:Min(0) @field:Max(MAX_PRICE) val price: Long,
    /** One for each time it can be bought. */
    @field:Size(min = 1, max = MAX_ITEMS)
    val items: List<
        @NotBlank
        @Size(max = MAX_CONTENT)
        String,
    >,
    /** The page of a game from the search. */
    @field:Size(max = MAX_URL) val url: String? = null,
)

data class OfferRequest(
    @field:NotBlank @field:Size(max = MAX_TITLE) val title: String,
    @field:Size(max = MAX_NOTE) val note: String,
    @field:Min(0) @field:Max(MAX_PRICE) val price: Long,
    @field:NotBlank @field:Size(max = MAX_CONTENT) val content: String,
    /** The page of a game from the search. */
    @field:Size(max = MAX_URL) val url: String? = null,
)

data class RestockRequest(
    @field:Size(min = 1, max = MAX_ITEMS)
    val items: List<
        @NotBlank
        @Size(max = MAX_CONTENT)
        String,
    >,
)

/** @property price what the buyer agrees to, in case it has changed */
data class BuyRequest(val price: Long)

data class BuyFlairRequest(val flair: Flair)

data class WearRequest(val flair: Flair?)

data class BuyNameColorRequest(val color: NameColor)

data class NameColorRequest(val color: NameColor?)

/**
 * @property message only for the megaphone
 * @property badge only for the badge
 */
data class BuyExtraRequest(
    val extra: ShopExtra,
    @field:Size(max = MAX_MESSAGE) val message: String? = null,
    val badge: UserBadge? = null,
)

/** A code that a games bot has found, for the others. */
data class ShareCodeRequest(
    val instanceId: String,
    val code: String,
    @field:Min(0) @field:Max(MAX_PRICE) val price: Long,
)
