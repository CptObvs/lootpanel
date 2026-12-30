package io.github.cptobvs.lootpanel.shop

import io.github.cptobvs.lootpanel.coin.CoinSource
import io.github.cptobvs.lootpanel.coin.Coins
import io.github.cptobvs.lootpanel.common.BadRequestException
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.common.NotFoundException
import io.github.cptobvs.lootpanel.leaderboard.LootChanged
import io.github.cptobvs.lootpanel.notification.OfferMade
import io.github.cptobvs.lootpanel.notification.RewardSold
import io.github.cptobvs.lootpanel.notification.StaffNotification
import io.github.cptobvs.lootpanel.notification.UserNotification
import io.github.cptobvs.lootpanel.user.Flair
import io.github.cptobvs.lootpanel.user.Permission
import io.github.cptobvs.lootpanel.user.UserRepository
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.util.UUID

@Service
class ShopServiceImpl(
    private val shop: ShopRepository,
    private val coins: Coins,
    private val users: UserRepository,
    private val events: ApplicationEventPublisher,
    private val clock: Clock,
) : ShopService {
    @Transactional(readOnly = true)
    override fun shop(userId: String): ShopResponse {
        val owned = shop.findFlairs(userId)
        return ShopResponse(
            coins = coins.balance(userId),
            rewards = shop.findRewards()
                .filter { if (it.approved) it.stock > 0 else it.sellerId == userId }
                .map { it.toResponse(userId) },
            purchases = shop.findPurchases(userId).map { it.toResponse() },
            flairs = Flair.entries.map { FlairResponse(it, it.price, it in owned) },
            wearing = users.findByIdOrNull(userId)!!.flair,
        )
    }

    @Transactional
    override fun buy(userId: String, rewardId: String, request: BuyRequest): PurchaseResponse {
        if (!shop.lockReward(rewardId)) throw NotFoundException(GONE)
        val reward = shop.findReward(rewardId)?.takeIf(Reward::approved) ?: throw NotFoundException(GONE)
        if (reward.sellerId == userId) throw BadRequestException("This is your own offer")
        if (reward.price != request.price) throw ConflictException("The price has changed")
        val content = shop.takeItem(rewardId) ?: throw ConflictException("Sold out")
        coins.spend(userId, CoinSource.SHOP, reward.price)
        val buyer = users.findByIdOrNull(userId)!!.username
        val purchase = StoredPurchase(
            id = UUID.randomUUID().toString(),
            userId = userId,
            username = buyer,
            sellerId = reward.sellerId,
            title = reward.title,
            content = content,
            price = reward.price,
            refunded = false,
            boughtAt = clock.instant(),
        )
        shop.addPurchase(purchase)
        if (reward.sellerId != null) {
            coins.add(reward.sellerId, CoinSource.SALES, reward.price)
            shop.delete(rewardId)
            events.publishEvent(
                UserNotification(reward.sellerId, RewardSold(reward.title, reward.price), instanceId = null),
            )
        }
        return purchase.toResponse()
    }

    @Transactional
    override fun offer(userId: String, request: OfferRequest): RewardResponse {
        // Also makes a second tab wait.
        val seller = users.findLockedById(userId)!!
        if (shop.countOffers(userId) >= MAX_OFFERS) throw ConflictException("You have too many offers")
        val id = store(request.title, request.note, request.price, listOf(request.content), userId)
        events.publishEvent(StaffNotification(Permission.MANAGE_SERVER, OfferMade(seller.username, request.title)))
        return shop.findReward(id)!!.toResponse(userId)
    }

    @Transactional
    override fun withdraw(userId: String, rewardId: String) {
        if (shop.findReward(rewardId)?.sellerId != userId) throw NotFoundException(GONE)
        delete(rewardId)
    }

    @Transactional
    override fun buyFlair(userId: String, flair: Flair) {
        val user = users.findLockedById(userId)!!
        if (!shop.addFlair(userId, flair)) throw ConflictException("You already have this")
        user.flair = flair
        users.flush()
        coins.spend(userId, CoinSource.SHOP, flair.price)
        events.publishEvent(LootChanged)
    }

    @Transactional
    override fun wear(userId: String, flair: Flair?) {
        if (flair != null && flair !in shop.findFlairs(userId)) throw BadRequestException("You do not have this")
        users.findLockedById(userId)!!.flair = flair
        events.publishEvent(LootChanged)
    }

    @Transactional(readOnly = true)
    override fun overview() = AdminShopResponse(
        rewards = shop.findRewards().map { it.toResponse(null) },
        purchases = shop.findLatestPurchases(SHOWN_PURCHASES).map {
            AdminPurchaseResponse(it.id, it.username, it.title, it.price, it.refunded, it.boughtAt)
        },
    )

    @Transactional
    override fun add(request: RewardRequest) {
        val _ = store(request.title, request.note, request.price, request.items, sellerId = null)
    }

    @Transactional
    override fun restock(rewardId: String, items: List<String>) {
        if (!shop.lockReward(rewardId)) throw NotFoundException(GONE)
        if (shop.findReward(rewardId)?.sellerId != null) throw BadRequestException("Users offer one at a time")
        shop.addItems(rewardId, items.map(String::trim))
    }

    override fun approve(rewardId: String) {
        if (!shop.approve(rewardId)) throw NotFoundException(GONE)
    }

    override fun delete(rewardId: String) {
        if (!shop.delete(rewardId)) throw NotFoundException(GONE)
    }

    @Transactional
    override fun refund(purchaseId: String) {
        val purchase = shop.findPurchase(purchaseId) ?: throw NotFoundException("Purchase not found")
        if (!shop.refund(purchaseId)) throw ConflictException("Already refunded")
        coins.add(purchase.userId, CoinSource.SHOP, purchase.price)
        purchase.sellerId?.let { coins.takeBack(it, CoinSource.SALES, purchase.price) }
    }

    /** Returns the id. */
    private fun store(title: String, note: String, price: Long, items: List<String>, sellerId: String?): String {
        val id = UUID.randomUUID().toString()
        shop.add(
            Reward(
                id = id,
                title = title.trim(),
                note = note.trim(),
                price = price,
                sellerId = sellerId,
                sellerName = null,
                approved = sellerId == null,
                stock = items.size,
                createdAt = clock.instant(),
            ),
        )
        shop.addItems(id, items.map(String::trim))
        return id
    }

    private fun Reward.toResponse(userId: String?) = RewardResponse(
        id = id,
        title = title,
        note = note,
        price = price,
        seller = sellerName,
        mine = userId != null && sellerId == userId,
        approved = approved,
        stock = stock,
    )

    private fun StoredPurchase.toResponse() = PurchaseResponse(id, title, content, price, refunded, boughtAt)

    private companion object {
        const val GONE = "This is no longer in the shop"
        const val MAX_OFFERS = 10
        const val SHOWN_PURCHASES = 50
    }
}
