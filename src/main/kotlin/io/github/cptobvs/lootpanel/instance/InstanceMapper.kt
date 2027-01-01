package io.github.cptobvs.lootpanel.instance

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.bot.Bots
import io.github.cptobvs.lootpanel.settings.SettingsService
import org.springframework.stereotype.Component

@Component
class InstanceMapper(
    private val bots: Bots,
    private val activations: TwitchActivations,
    private val storeLogins: StoreLogins,
    private val kickLogins: KickLogins,
    private val dropsLogins: DropsLogins,
    private val unlinkedGames: UnlinkedGames,
    private val dropsOutlooks: DropsOutlooks,
    private val steamStates: SteamStates,
    private val outdatedBots: OutdatedBots,
    private val crashingBots: CrashingBots,
    private val idleBots: IdleBots,
    private val missingStreamers: MissingStreamers,
    private val settings: SettingsService,
    private val wakeTimes: WakeTimes,
) {
    fun toResponse(instance: Instance): InstanceResponse {
        val isRunning = instance.status == InstanceStatus.RUNNING
        val activation = activations[instance]
        return InstanceResponse(
            id = instance.id,
            userId = instance.userId,
            name = instance.name,
            minerType = instance.type,
            status = instance.status,
            lastError = instance.lastError,
            crashing = isRunning && instance.id in crashingBots,
            idleSince = idleBots[instance].takeIf { isRunning },
            hasWebUi = isRunning && bots.find(instance.type)?.webUi != null,
            twitchUsername = instance.twitchUsername,
            unknownUsername = instance.twitchUsername?.let { it in missingStreamers } == true,
            activationCode = activation?.code,
            activationUrl = activation?.url,
            kickLogin = kickLogins[instance],
            needsLogin = dropsLogins.isMissing(instance),
            unlinkedGames = unlinkedGames[instance].orEmpty(),
            dropsOutlook = dropsOutlooks[instance],
            steamState = steamStates[instance],
            steamLogin = instance.steamLogin,
            steamSettings = instance.steamSettings,
            streamers = instance.streamers,
            games = instance.games,
            skipGames = instance.skipGames.takeIf { instance.type in BotType.WITH_GAMES },
            dropsOrder = instance.dropsOrder.takeIf { instance.type == BotType.KICK_DROPS },
            kickSettings = instance.kickSettings,
            dropsOnly = instance.dropsOnly.takeIf { instance.type == BotType.KICK_DROPS },
            waitsForDrops = instance.isAsleep,
            wakesAt = if (instance.isAsleep) wakeTimes[instance] else null,
            retryAt = instance.retryAt.takeIf { instance.status == InstanceStatus.STOPPED },
            pointsSettings = instance.pointsSettings,
            claimSettings = instance.claimSettings,
            shortestIntervalHours = instance.claimSettings?.let { settings.get().gamesIntervalHours },
            stores = instance.stores,
            loginStore = instance.loginStore,
            storeLogins = storeLogins[instance],
            restartRequired = instance.restartRequired,
            updateAvailable = isRunning && instance.id in outdatedBots,
            createdAt = instance.createdAt,
            lastStartedAt = instance.lastStartedAt,
            lastStoppedAt = instance.lastStoppedAt,
            expiresAt = instance.expiresAt,
            pinned = instance.pinned,
        )
    }
}
