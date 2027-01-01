package io.github.cptobvs.lootpanel.shop

import io.github.cptobvs.lootpanel.chat.ChatService
import io.github.cptobvs.lootpanel.coin.CoinSource
import io.github.cptobvs.lootpanel.coin.Coins
import io.github.cptobvs.lootpanel.common.BadRequestException
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.common.ForbiddenException
import io.github.cptobvs.lootpanel.common.NotFoundException
import io.github.cptobvs.lootpanel.cover.CoverRequest
import io.github.cptobvs.lootpanel.cover.CoverService
import io.github.cptobvs.lootpanel.cover.storeOfPage
import io.github.cptobvs.lootpanel.instance.InstanceService
import io.github.cptobvs.lootpanel.leaderboard.LootChanged
import io.github.cptobvs.lootpanel.mine.MineService
import io.github.cptobvs.lootpanel.notification.OfferMade
import io.github.cptobvs.lootpanel.notification.RewardSold
import io.github.cptobvs.lootpanel.notification.StaffNotification
import io.github.cptobvs.lootpanel.notification.UserNotification
import io.github.cptobvs.lootpanel.results.RedeemedCodeRepository
import io.github.cptobvs.lootpanel.results.ResultsService
import io.github.cptobvs.lootpanel.user.CurrentUser
import io.github.cptobvs.lootpanel.user.Flair
import io.github.cptobvs.lootpanel.user.NameColor
import io.github.cptobvs.lootpanel.user.Permission
import io.github.cptobvs.lootpanel.user.User
import io.github.cptobvs.lootpanel.user.UserBadge
import io.github.cptobvs.lootpanel.user.UserRepository
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Duration
import java.util.UUID

@Service
class ShopServiceImpl(
    private val shop: ShopRepository,
    private val coins: Coins,
    private val users: UserRepository,
    private val instances: InstanceService,
    private val results: ResultsService,
    private val redeemedCodes: RedeemedCodeRepository,
    private val mine: MineService,
    private val chat: ChatService,
    private val covers: CoverService,
    private val events: ApplicationEventPublisher,
    private val clock: Clock,
) : ShopService {
    @Transactional(readOnly = true)
    override fun shop(userId: String): ShopResponse {
        val owned = shop.findFlairs(userId)
        val ownedColors = shop.findNameColors(userId)
        val user = users.findByIdOrNull(userId)!!
        return ShopResponse(
            coins = coins.balance(userId),
            rewards = shop.findRewards()
                .filter { if (it.approved) it.stock > 0 else it.sellerId == userId }
                .map { it.toResponse(userId) },
            purchases = shop.findPurchases(userId).map { it.toResponse() },
            flairs = Flair.entries.map { FlairResponse(it, it.price, it in owned) },
            wearing = user.flair,
            nameColors = NameColor.entries.map { NameColorResponse(it, it.price, it in ownedColors) },
            nameColor = user.nameColor,
            extras = ShopExtra.entries.map {
                ExtraResponse(it, it.price, if (it == ShopExtra.STREAK_SHIELD) shop.countShields(userId) else null)
            },
        )
    }

    @Transactional
    override fun buy(userId: String, rewardId: String, request: BuyRequest): PurchaseResponse {
        if (!shop.lockReward(rewardId)) throw NotFoundException(GONE)
        val reward = shop.findReward(rewardId)?.takeIf(Reward::approved) ?: throw NotFoundException(GONE)
        if (reward.sellerId == userId) throw BadRequestException("This is your own offer")
        if (reward.price != request.price) throw ConflictException("The price has changed")
        if (reward.price == 0L && shop.hasTakenFree(userId, reward.title)) {
            throw ConflictException("You already have this")
        }
        val content = shop.takeItem(rewardId) ?: throw ConflictException("Sold out")
        if (reward.price > 0) coins.spend(userId, CoinSource.SHOP, reward.price)
        val buyer = users.findByIdOrNull(userId)!!.username
        val purchase = StoredPurchase(
            id = UUID.randomUUID().toString(),
            userId = userId,
            username = buyer,
            sellerId = reward.sellerId,
            title = reward.title,
            content = content,
            price = reward.price,
            url = reward.url,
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
        val seller = lockSeller(userId)
        val id = store(request.title, request.note, request.price, listOf(request.content), userId, url = request.url)
        events.publishEvent(StaffNotification(Permission.MANAGE_SERVER, OfferMade(seller.username, request.title)))
        return shop.findReward(id)!!.toResponse(userId)
    }

    @Transactional
    override fun withdraw(userId: String, rewardId: String) {
        if (!shop.lockReward(rewardId) || shop.findReward(rewardId)?.sellerId != userId) throw NotFoundException(GONE)
        delete(rewardId)
    }

    @Transactional
    override fun shareCode(user: CurrentUser, request: ShareCodeRequest): RewardResponse {
        val bot = instances.require(request.instanceId, user)
        if (bot.userId != user.id) throw ForbiddenException("Only the owner can share the codes of a bot")
        val _ = lockSeller(user.id)
        val game = results.freeGames(bot.id, user).games.find { it.code == request.code }
            ?: throw NotFoundException("Code not found")
        if (game.redeemed) throw ConflictException("This code is already ticked off")
        // The owner can remove the tick, and another bot can have the same code.
        if (shop.hasOffered(user.id, request.code)) throw ConflictException("You have already given this code away")
        redeemedCodes.add(bot.id, request.code)
        val id = store(
            title = game.title.take(MAX_TITLE),
            note = game.redeemOn ?: game.store.logName,
            price = request.price,
            items = listOf(request.code),
            sellerId = user.id,
            approved = true,
        )
        return shop.findReward(id)!!.toResponse(user.id)
    }

    /** Also makes a second tab wait. */
    private fun lockSeller(userId: String): User {
        val seller = users.findLockedById(userId)!!
        if (shop.countOffers(userId) >= MAX_OFFERS) throw ConflictException("You have too many offers")
        return seller
    }

    @Transactional
    override fun buyFlair(userId: String, flair: Flair) {
        val price = flair.price ?: throw BadRequestException(NOT_FOR_SALE)
        val user = users.findLockedById(userId)!!
        if (!shop.addFlair(userId, flair)) throw ConflictException("You already have this")
        user.flair = flair
        users.flush()
        coins.spend(userId, CoinSource.SHOP, price)
        events.publishEvent(LootChanged)
    }

    @Transactional
    override fun wear(userId: String, flair: Flair?) {
        if (flair != null && flair !in shop.findFlairs(userId)) throw BadRequestException("You do not have this")
        users.findLockedById(userId)!!.flair = flair
        events.publishEvent(LootChanged)
    }

    @Transactional
    override fun buyNameColor(userId: String, color: NameColor) {
        val price = color.price ?: throw BadRequestException(NOT_FOR_SALE)
        val user = users.findLockedById(userId)!!
        if (!shop.addNameColor(userId, color)) throw ConflictException("You already have this")
        user.nameColor = color
        users.flush()
        coins.spend(userId, CoinSource.SHOP, price)
        events.publishEvent(LootChanged)
    }

    @Transactional
    override fun chooseNameColor(userId: String, color: NameColor?) {
        if (color != null && color !in shop.findNameColors(userId)) throw BadRequestException("You do not have this")
        users.findLockedById(userId)!!.nameColor = color
        events.publishEvent(LootChanged)
    }

    @Transactional
    override fun buyExtra(userId: String, request: BuyExtraRequest) {
        // The mine is always locked before the coins, and the shaft of all users after them.
        if (request.extra == ShopExtra.GOLD_VEIN) {
            val _ = mine.buyVein(userId, request.extra.price)
            return
        }
        if (request.extra == ShopExtra.BADGE) wearBadge(userId, request.badge)
        coins.spend(userId, CoinSource.SHOP, request.extra.price)
        when (request.extra) {
            ShopExtra.STREAK_SHIELD -> {
                if (!shop.addShield(userId, MAX_SHIELDS)) {
                    throw ConflictException("You cannot have more of these")
                }
            }

            ShopExtra.GOLD_VEIN, ShopExtra.BADGE -> {}

            ShopExtra.MEGAPHONE -> {
                val message = request.message?.takeIf(String::isNotBlank)
                    ?: throw BadRequestException("message: must not be blank")
                val _ = chat.send(userId, message, loud = true)
            }
        }
    }

    /** A new one takes the place of the one before. */
    private fun wearBadge(userId: String, badge: UserBadge?) {
        val user = users.findLockedById(userId)!!
        user.badge = badge ?: throw BadRequestException("badge: must not be null")
        user.badgeUntil = clock.instant() + BADGE_LASTS
        users.flush()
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
        val _ = store(request.title, request.note, request.price, request.items, sellerId = null, url = request.url)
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

    @Transactional
    override fun delete(rewardId: String) {
        // A code of a bot is open again.
        shop.findReward(rewardId)?.sellerId?.let { seller ->
            shop.findItems(rewardId).forEach { redeemedCodes.removeOf(seller, it) }
        }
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
    private fun store(
        title: String,
        note: String,
        price: Long,
        items: List<String>,
        sellerId: String?,
        approved: Boolean = sellerId == null,
        url: String? = null,
    ): String {
        if (url != null && storeOfPage(url) == null) throw BadRequestException("This is not the page of a game")
        val id = UUID.randomUUID().toString()
        shop.add(
            Reward(
                id = id,
                title = title.trim(),
                note = note.trim(),
                price = price,
                sellerId = sellerId,
                sellerName = null,
                approved = approved,
                stock = items.size,
                url = url,
                createdAt = clock.instant(),
            ),
        )
        shop.addItems(id, items.map(String::trim))
        return id
    }

    private fun Reward.toResponse(userId: String?): RewardResponse {
        val store = url?.let(::storeOfPage)
        return RewardResponse(
            id = id,
            title = title,
            note = note,
            price = price,
            seller = sellerName,
            mine = userId != null && sellerId == userId,
            approved = approved,
            stock = stock,
            url = url,
            store = store,
            coverUrl = store?.let { covers.pathFor(CoverRequest(it, title, url)) },
        )
    }

    private fun StoredPurchase.toResponse() = PurchaseResponse(id, title, content, price, url, refunded, boughtAt)

    private companion object {
        const val GONE = "This is no longer in the shop"
        const val NOT_FOR_SALE = "This is only found in the mine"
        val BADGE_LASTS: Duration = Duration.ofDays(1)
        const val MAX_OFFERS = 10
        const val MAX_SHIELDS = 3
        const val SHOWN_PURCHASES = 50
    }
}
