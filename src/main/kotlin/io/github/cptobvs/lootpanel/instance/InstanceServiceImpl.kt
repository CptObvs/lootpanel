package io.github.cptobvs.lootpanel.instance

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.bot.Bots
import io.github.cptobvs.lootpanel.bot.GameStore
import io.github.cptobvs.lootpanel.bot.GamesBot
import io.github.cptobvs.lootpanel.common.BadGatewayException
import io.github.cptobvs.lootpanel.common.BadRequestException
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.common.ForbiddenException
import io.github.cptobvs.lootpanel.common.NotFoundException
import io.github.cptobvs.lootpanel.docker.DockerClient
import io.github.cptobvs.lootpanel.docker.DockerException
import io.github.cptobvs.lootpanel.settings.SettingsService
import io.github.cptobvs.lootpanel.store.BrowserStores
import io.github.cptobvs.lootpanel.store.StoreRepository
import io.github.cptobvs.lootpanel.user.CurrentUser
import io.github.cptobvs.lootpanel.user.Permission
import io.github.cptobvs.lootpanel.user.UserRepository
import io.github.cptobvs.lootpanel.user.maxBots
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Duration

@Service
class InstanceServiceImpl(
    private val instances: InstanceRepository,
    private val users: UserRepository,
    private val lifecycle: InstanceLifecycle,
    private val mapper: InstanceMapper,
    private val bots: Bots,
    private val docker: DockerClient,
    private val events: ApplicationEventPublisher,
    private val clock: Clock,
    private val settings: SettingsService,
    private val browserStores: BrowserStores,
    private val accounts: StoreRepository,
) : InstanceService {
    @Transactional(readOnly = true)
    override fun list(user: CurrentUser): List<InstanceResponse> {
        val visible = if (user.can(Permission.ACCESS_ALL_BOTS)) {
            instances.findAllByOrderByCreatedAt()
        } else {
            instances.findByUserIdOrderByCreatedAt(user.id)
        }
        return visible.map(mapper::toResponse)
    }

    @Transactional(readOnly = true)
    override fun require(id: String, user: CurrentUser): Instance =
        instances.findByIdOrNull(id)?.takeIf { user.canAccessBotsOf(it.userId) }
            ?: throw NotFoundException(NOT_FOUND)

    @Transactional(readOnly = true)
    override fun get(id: String, user: CurrentUser) = mapper.toResponse(require(id, user))

    @Transactional
    override fun create(user: CurrentUser, request: CreateInstanceRequest): InstanceResponse {
        checkLimit(user.id)
        if (bots.find(request.minerType) == null) throw BadRequestException("miner_type: is unknown")
        val claimsGames = request.minerType == BotType.GAMES
        val watchesStreamers = request.minerType == BotType.TWITCH_POINTS
        if (watchesStreamers && request.twitchUsername == null) {
            throw BadRequestException("twitch_username: is required for the points miner")
        }
        val instance = Instance(
            userId = user.id,
            type = request.minerType,
            name = request.name.toName(),
            twitchUsername = request.twitchUsername.takeIf { watchesStreamers },
            streamers = if (watchesStreamers) request.streamers.distinctNames() else emptyList(),
            stores = if (claimsGames) request.stores.distinct() else emptyList(),
            pointsSettings = if (watchesStreamers) PointsSettings() else null,
            claimSettings = if (claimsGames) defaultClaimSettings() else null,
            createdAt = clock.instant(),
        )
        if (request.minerType == BotType.STEAM) {
            instance.steamLogin = checkSteamLogin(request.steamLogin)
            instance.steamSettings = SteamSettings()
        }
        if (request.minerType == BotType.KICK_DROPS) instance.kickSettings = KickSettings()
        return changed(instances.save(instance))
    }

    @Transactional
    override fun update(id: String, user: CurrentUser, request: UpdateInstanceRequest): InstanceResponse {
        val instance = requireLocked(id, user)
        if (request.streamers != null || request.pointsSettings != null) instance.requireType(BotType.TWITCH_POINTS)
        if (request.stores != null || request.claimSettings != null) instance.requireType(BotType.GAMES)
        if (request.steamSettings != null) instance.requireType(BotType.STEAM)
        if (instance.type == BotType.STEAM) checkSteamGames(request.games)
        val gameOptions = listOfNotNull(request.games, request.skipGames)
        if (gameOptions.isNotEmpty() && instance.type !in BotType.WITH_GAMES) instance.requireType(BotType.KICK_DROPS)
        val kickOptions = listOfNotNull(request.dropsOrder, request.dropsOnly, request.kickSettings)
        if (kickOptions.isNotEmpty()) instance.requireType(BotType.KICK_DROPS)
        request.claimSettings?.let { checkInterval(it, instance.claimSettings) }

        request.name?.let { instance.name = it.toName() }
        request.dropsOnly?.let { instance.dropsOnly = it }
        val before = instance.botSettings()
        request.streamers?.let { instance.streamers = it.distinctNames() }
        request.games?.let { instance.games = it.map(String::trim).distinctNames() }
        request.skipGames?.let { instance.skipGames = it }
        request.dropsOrder?.let { instance.dropsOrder = it }
        request.pointsSettings?.let { instance.pointsSettings = it }
        request.claimSettings?.let { instance.claimSettings = it }
        request.steamSettings?.let { instance.steamSettings = it }
        request.kickSettings?.let { instance.kickSettings = it }
        request.stores?.let { wanted ->
            // Otherwise nobody could see the account any more, but it would stay taken.
            (instance.stores - wanted.toSet()).forEach { accounts.delete(id, it) }
            instance.stores = wanted.distinct()
        }
        if (instance.botSettings() != before) instance.settingsChangedAt = clock.instant()
        return changed(instance)
    }

    override fun delete(id: String, user: CurrentUser) {
        require(id, user)
        lifecycle.delete(id)
    }

    override fun deleteAllOf(userId: String) {
        val all = instances.findByUserIdOrderByCreatedAt(userId)
        if (all.any { it.status == InstanceStatus.STARTING || it.status == InstanceStatus.STOPPING }) {
            throw ConflictException("A bot of this user is just starting or stopping. Try again in a moment.")
        }
        all.forEach { lifecycle.delete(it.id) }
    }

    override fun stopAllOf(userId: String) {
        changeAll(instances.findActive().filter { it.userId == userId }, lifecycle::stop)
    }

    override fun startAll() =
        changeAll(instances.findStartable().filter { bots.find(it.type) != null }, lifecycle::start)

    override fun stopAll() = changeAll(instances.findActive(), lifecycle::stop)

    override fun stopAllAndWait() {
        val end = System.nanoTime() + STOP_ALL_TIMEOUT.toNanos()
        while (instances.existsByStatusNot(InstanceStatus.STOPPED) || instances.findActive().isNotEmpty()) {
            if (System.nanoTime() > end) {
                throw ConflictException("Not all bots could be stopped. Try again in a moment.")
            }
            // Again each time, because bots that are just starting can only be stopped afterwards.
            stopAll()
            Thread.sleep(STOP_ALL_POLL)
        }
    }

    override fun restartAll() = changeAll(instances.findByStatus(InstanceStatus.RUNNING), lifecycle::restart)

    override fun start(id: String, user: CurrentUser) = change(id, user, lifecycle::start)

    override fun stop(id: String, user: CurrentUser) = change(id, user, lifecycle::stop)

    override fun restart(id: String, user: CurrentUser) = change(id, user, lifecycle::restart)

    @Transactional
    override fun extend(id: String, user: CurrentUser): InstanceResponse {
        val instance = requireLocked(id, user)
        instance.requireRunning()
        instance.expiresAt = settings.get().expiryFrom(clock.instant())
        return changed(instance)
    }

    @Transactional
    override fun pin(id: String, user: CurrentUser, pinned: Boolean): InstanceResponse {
        // Two at once would pin two bots.
        val _ = users.findLockedById(user.id)
        val instance = requireLocked(id, user)
        if (instance.userId != user.id) throw ForbiddenException("Only the owner can pin a bot")
        if (pinned) {
            (instances.findPinnedIds(user.id) - id).mapNotNull(instances::findLockedById).forEach {
                it.pinned = false
                events.publishEvent(InstanceChanged(it))
            }
        }
        instance.pinned = pinned
        return changed(instance)
    }

    override fun openLogin(id: String, user: CurrentUser, store: GameStore): InstanceResponse {
        val instance = require(id, user)
        instance.requireType(BotType.GAMES)
        if (store !in instance.stores) throw BadRequestException("store: is not selected for this bot")
        if (store == GameStore.EPIC) throw BadRequestException("store: the bot never opens Epic in its browser")
        return mapper.toResponse(lifecycle.openLogin(id, store))
    }

    @Transactional
    override fun confirmLogin(id: String, user: CurrentUser): InstanceResponse {
        val instance = requireLocked(id, user)
        val store = instance.loginStore ?: throw ConflictException("No login is open")
        instance.signedInStores = (instance.signedInStores + store).distinct()
        return changed(instance)
    }

    override fun stats(id: String, user: CurrentUser): InstanceStats {
        val instance = require(id, user)
        instance.requireRunning()
        val stats = try {
            docker.stats(listOf(instance.containerName)).getValue(instance.containerName)
        } catch (e: DockerException) {
            throw BadGatewayException("Docker does not report the usage: ${e.message}")
        }
        return InstanceStats(stats.cpuPercent, stats.memoryBytes, stats.memoryLimitBytes)
    }

    /** Like [require], and waits for other transactions that change the bot. */
    private fun requireLocked(id: String, user: CurrentUser): Instance =
        instances.findLockedById(id)?.takeIf { user.canAccessBotsOf(it.userId) }
            ?: throw NotFoundException(NOT_FOUND)

    private fun change(id: String, user: CurrentUser, action: (String) -> Instance): InstanceResponse {
        require(id, user)
        return mapper.toResponse(action(id))
    }

    private fun changeAll(candidates: List<Instance>, action: (String) -> Instance): BulkResponse {
        val changed = candidates.count {
            try {
                val _ = action(it.id)
                true
            } catch (_: ConflictException) {
                false // Its owner was faster.
            }
        }
        return BulkResponse(changed)
    }

    private fun changed(instance: Instance): InstanceResponse {
        events.publishEvent(InstanceChanged(instance))
        return mapper.toResponse(instance)
    }

    /** Locks the user, so that parallel requests cannot exceed the limit. */
    private fun checkLimit(userId: String) {
        val limit = users.findLockedById(userId)!!.maxBots(settings.get()) ?: return
        if (instances.countByUserId(userId) >= limit) {
            throw BadRequestException("You can have at most $limit bots")
        }
    }

    private fun defaultClaimSettings(): ClaimSettings {
        val rules = settings.get()
        return ClaimSettings(dailyAt = rules.gamesDailyAt.takeIf { rules.gamesIntervalHours <= HOURS_PER_DAY })
    }

    /** A schedule from before the admin has raised the limit may stay. [WakeTimes] applies the limit anyway. */
    private fun checkInterval(wanted: ClaimSettings, saved: ClaimSettings?) {
        if (wanted.intervalHours == saved?.intervalHours && wanted.dailyAt == saved?.dailyAt) return
        val shortest = settings.get().gamesIntervalHours
        val hours = if (wanted.dailyAt == null) wanted.intervalHours ?: return else HOURS_PER_DAY
        if (hours < shortest) throw BadRequestException("interval_hours: must be at least $shortest")
    }

    /** Steam bots learn their games while they are running. */
    private fun Instance.botSettings(): List<Any?> {
        val gameChoice = if (type == BotType.STEAM) null else games to skipGames
        // The panel claims games itself, so that needs no restart.
        val steam = steamSettings?.copy(claimGames = false, claimExtras = false)
        val claims = claimSettings?.copy(epicAndroid = false, epicIos = false, epicDiscounts = false)
        val stores = browserStores[this]
        return listOf(streamers, gameChoice, dropsOrder, kickSettings, pointsSettings, claims, steam, stores)
    }

    private fun checkSteamLogin(name: String?): String {
        val login = name?.lowercase() ?: throw BadRequestException("steam_login: is required for the Steam bot")
        if (instances.existsBySteamLogin(login)) {
            throw ConflictException("There is already a bot for this Steam account")
        }
        if (instances.countBySteamLoginNotNull() >= MAX_STEAM_BOTS) {
            throw ConflictException("This server already has $MAX_STEAM_BOTS Steam bots, which is the limit")
        }
        return login
    }

    private fun checkSteamGames(games: List<String>?) {
        if (games?.any { it.toLongOrNull() == null } == true) throw BadRequestException("games: must be ids of Steam")
    }

    /** Twitch and Kick do not tell upper and lower case apart. */
    private fun List<String>.distinctNames() = distinctBy(String::lowercase)

    private fun String?.toName() = this?.trim()?.ifEmpty { null }

    private companion object {
        const val HOURS_PER_DAY = 24

        /** ArchiSteamFarm advises against running more accounts. */
        const val MAX_STEAM_BOTS = 10
        val STOP_ALL_TIMEOUT: Duration = Duration.ofMinutes(2)
        val STOP_ALL_POLL: Duration = Duration.ofMillis(200)
        const val NOT_FOUND = "Instance not found"
    }
}
