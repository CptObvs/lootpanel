package io.github.cptobvs.lootpanel.leaderboard

import io.github.cptobvs.lootpanel.bot.GameStore
import io.github.cptobvs.lootpanel.cover.CoverRequest
import io.github.cptobvs.lootpanel.cover.CoverService
import io.github.cptobvs.lootpanel.cover.simplified
import io.github.cptobvs.lootpanel.epic.withoutPlatform
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceRepository
import io.github.cptobvs.lootpanel.results.FreeGame
import io.github.cptobvs.lootpanel.results.GameState
import io.github.cptobvs.lootpanel.steam.SteamModes
import io.github.cptobvs.lootpanel.user.UserRepository
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClientException
import java.time.Clock
import java.time.Duration
import java.time.Instant

@Service
class SharedGamesServiceImpl(
    private val users: UserRepository,
    private val instances: InstanceRepository,
    private val games: BotGames,
    private val modes: GameModeRepository,
    private val steam: SteamModes,
    private val covers: CoverService,
    private val clock: Clock,
) : SharedGamesService {
    private val logger = LoggerFactory.getLogger(javaClass)

    /** @property key the title without spelling details, which differ between the stores */
    private data class OwnedGame(val key: String, val title: String, val ownerIds: Set<String>)

    private data class Find(
        val title: String,
        val store: GameStore,
        val coverUrl: String,
        val time: Instant,
        val ownerIds: Set<String>,
    )

    @Volatile private var finds: List<Find> = emptyList()

    /** The newest first. Finding them takes too long for every visitor. */
    @Volatile private var known: List<OwnedGame> = emptyList()

    override fun list(): List<SharedGame> {
        // Whoever hides now must not be seen any more.
        val names = visibleUsers()
        return known.map { SharedGame(it.title, it.ownerIds.mapNotNull(names::get).sortedBy(String::lowercase)) }
            .filter { it.owners.size >= MIN_OWNERS }
            .sortedByDescending { it.owners.size }
            .take(MAX_GAMES)
    }

    override fun latest(): List<LatestFind> {
        val names = visibleUsers()
        return finds.map {
            LatestFind(it.title, it.store, it.coverUrl, it.time, it.ownerIds.mapNotNull(names::get))
        }.filter { it.owners.isNotEmpty() }.take(MAX_GAMES)
    }

    @Scheduled(initialDelayString = INTERVAL, fixedDelayString = INTERVAL)
    fun refresh() {
        val owned = findOwned()
        finds = findLatest(owned)
        val shared = findShared(owned)
        val asked = modes.findAll().keys
        val unknown = shared.filter { it.key !in asked }
        try {
            // Only a few each time, Steam does not like many questions at once.
            unknown.take(MAX_QUESTIONS).forEach { modes.add(it.key, steam.isOnline(it.title)) }
        } catch (e: RestClientException) {
            logger.warn("Could not ask Steam about games: {}", e.message)
        }
        val online = modes.findAll().filterValues { it }.keys
        known = shared.filter { it.key in online }
    }

    /** All games with the ids of their owners, the newest first. */
    private fun findOwned(): List<Pair<String, FreeGame>> {
        val visible = visibleUsers().keys
        return instances.findAll().filter { it.userId in visible }.groupBy(Instance::userId)
            .flatMap { (userId, bots) -> games.of(bots).filter(::isOwned).map { userId to it } }
            .sortedByDescending { (_, game) -> game.time ?: Instant.MIN }
    }

    private fun findShared(owned: List<Pair<String, FreeGame>>): List<OwnedGame> = byTitle(owned)
        .map { (key, found) ->
            OwnedGame(key, found.first().second.title.take(MAX_TITLE_LENGTH), found.map { it.first }.toSet())
        }
        .filter { it.ownerIds.size >= MIN_OWNERS }

    /** Only a few of each user, otherwise a new bot fills the list on its first day. */
    private fun findLatest(owned: List<Pair<String, FreeGame>>): List<Find> {
        val start = clock.instant() - LATELY
        val claimed = owned.filter { (_, game) ->
            game.state == GameState.CLAIMED && game.time?.isAfter(start) == true
        }
        return byTitle(claimed.groupBy { it.first }.values.flatMap { it.take(MAX_LATEST_OF_USER) })
            .map { (_, found) ->
                val newest = found.maxBy { (_, game) -> game.time!! }.second
                Find(
                    title = newest.title.take(MAX_TITLE_LENGTH),
                    store = newest.store,
                    coverUrl = covers.pathFor(CoverRequest(newest.store, newest.title, newest.url)),
                    time = newest.time!!,
                    ownerIds = found.map { it.first }.toSet(),
                )
            }
            .sortedByDescending(Find::time)
    }

    private fun byTitle(owned: List<Pair<String, FreeGame>>) =
        owned.groupBy { (_, game) -> game.title.simplified().take(MAX_TITLE_LENGTH) }.filterKeys(String::isNotEmpty)

    /** Games for phones have no company on a PC. */
    private fun isOwned(game: FreeGame) = game.state != GameState.OPEN && withoutPlatform(game.title) == game.title

    private fun visibleUsers(): Map<String, String> =
        users.findAllByOrderByCreatedAt().filter { it.onLeaderboard && !it.blocked }.associate { it.id to it.username }

    private companion object {
        const val INTERVAL = "\${app.bots.shared-games-interval}"
        const val MIN_OWNERS = 2
        const val MAX_GAMES = 5
        const val MAX_LATEST_OF_USER = 2
        val LATELY: Duration = Duration.ofDays(7)
        const val MAX_QUESTIONS = 5
        const val MAX_TITLE_LENGTH = 200
    }
}
