package io.github.cptobvs.lootpanel.shop

import io.github.cptobvs.lootpanel.user.Flair
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.time.Instant

private const val MAX_TITLE = 100
private const val MAX_NOTE = 300
private const val MAX_CONTENT = 500
private const val MAX_ITEMS = 200
private const val MAX_PRICE = 1_000_000L

/**
 * @property sellerId the user who offers it, null for the admins
 * @property approved whether an admin has let the offer of a user into the shop
 * @property stock how many are left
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
    val refunded: Boolean,
    val boughtAt: Instant,
)

/** @property seller null for the admins */
data class RewardResponse(
    val id: String,
    val title: String,
    val note: String,
    val price: Long,
    val seller: String?,
    val mine: Boolean,
    val approved: Boolean,
    val stock: Int,
)

/** @property content the key or whatever the buyer gets */
data class PurchaseResponse(
    val id: String,
    val title: String,
    val content: String,
    val price: Long,
    val refunded: Boolean,
    val boughtAt: Instant,
)

data class FlairResponse(val flair: Flair, val price: Long, val owned: Boolean)

/**
 * @property rewards also those of the user that still wait for an admin
 * @property wearing the picture next to the name, null without one
 */
data class ShopResponse(
    val coins: Long,
    val rewards: List<RewardResponse>,
    val purchases: List<PurchaseResponse>,
    val flairs: List<FlairResponse>,
    val wearing: Flair?,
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
    @field:Min(1) @field:Max(MAX_PRICE) val price: Long,
    /** One for each time it can be bought. */
    @field:Size(min = 1, max = MAX_ITEMS)
    val items: List<
        @NotBlank
        @Size(max = MAX_CONTENT)
        String,
    >,
)

data class OfferRequest(
    @field:NotBlank @field:Size(max = MAX_TITLE) val title: String,
    @field:Size(max = MAX_NOTE) val note: String,
    @field:Min(1) @field:Max(MAX_PRICE) val price: Long,
    @field:NotBlank @field:Size(max = MAX_CONTENT) val content: String,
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
