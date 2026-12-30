package io.github.cptobvs.lootpanel.shop

import io.github.cptobvs.lootpanel.user.CurrentUser
import io.github.cptobvs.lootpanel.user.Flair
import io.github.cptobvs.lootpanel.user.NameColor

/** Where coins turn into keys and other rewards. */
interface ShopService {
    fun shop(userId: String): ShopResponse

    fun buy(userId: String, rewardId: String, request: BuyRequest): PurchaseResponse

    /** Something of the user's own, for the coins of a buyer. An admin has to approve it first. */
    fun offer(userId: String, request: OfferRequest): RewardResponse

    fun withdraw(userId: String, rewardId: String)

    /** Also puts it next to the name. */
    fun buyFlair(userId: String, flair: Flair)

    fun wear(userId: String, flair: Flair?)

    /** Also uses it. */
    fun buyNameColor(userId: String, color: NameColor)

    fun chooseNameColor(userId: String, color: NameColor?)

    fun buyExtra(userId: String, request: BuyExtraRequest)

    /** Puts a code of a games bot into the shop and ticks it off there. Taking it back undoes both. */
    fun shareCode(user: CurrentUser, request: ShareCodeRequest): RewardResponse

    fun overview(): AdminShopResponse

    fun add(request: RewardRequest)

    fun restock(rewardId: String, items: List<String>)

    fun approve(rewardId: String)

    fun delete(rewardId: String)

    /** For a key that did not work. The seller has to give the coins back. */
    fun refund(purchaseId: String)
}
