package io.github.cptobvs.lootpanel.cover

import io.github.cptobvs.lootpanel.bot.GameStore
import io.github.cptobvs.lootpanel.common.SlidingWindow
import io.github.cptobvs.lootpanel.common.TooManyRequestsException
import io.github.cptobvs.lootpanel.user.CurrentUser
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.constraints.Size
import org.slf4j.LoggerFactory
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.stereotype.Service
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.client.RestClientException
import java.time.Clock
import java.time.Duration

/** @property url its page in the store */
data class StoreGame(val store: GameStore, val title: String, val url: String)

/** A store whose games can be searched without an account. Epic has no search for programs. */
interface SearchableStore {
    /** Fails with a RestClientException if there is no answer. */
    fun search(text: String): List<StoreGame>
}

private val PAGES = mapOf(
    GameStore.STEAM to Regex("""https://store\.steampowered\.com/app/\d+"""),
    GameStore.GOG to Regex("""https://www\.gog\.com/game/\w+"""),
)

/** Null for everything that is not the page of a game, so nobody can pass on other links. */
fun storeOfPage(url: String): GameStore? = PAGES.entries.find { (_, page) -> page.matches(url) }?.key

/** Finds games by a part of their title. Visitors ask the server, so their browsers do not contact the stores. */
@Service
class GameSearch(private val stores: List<SearchableStore>, clock: Clock) {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val searches = SlidingWindow(WINDOW, MAX_IN_WINDOW, clock)

    fun search(userId: String, text: String): List<StoreGame> {
        if (searches.add(userId) > MAX_IN_WINDOW) throw TooManyRequestsException("Too many searches. Wait a moment.")
        val start = text.simplified()
        return stores.flatMap { it.searchOrNothing(text).withIndex() }
            // The stores take turns, but what begins with the text comes first.
            .sortedWith(compareBy({ (_, game) -> !game.title.simplified().startsWith(start) }, { it.index }))
            .map { it.value }
    }

    /** Only a game with exactly this name. A store that the [hint] names comes first, because the key may be for it. */
    fun find(title: String, hint: String): StoreGame? {
        val wanted = title.simplified().ifEmpty { return null }
        val found = stores.flatMap { it.searchOrNothing(title) }.filter { it.title.simplified() == wanted }
        return found.find { hint.contains(it.store.logName, ignoreCase = true) } ?: found.firstOrNull()
    }

    /** One store that does not answer must not hide the other. */
    private fun SearchableStore.searchOrNothing(text: String) = try {
        search(text).filter { storeOfPage(it.url) == it.store }.take(MAX_PER_STORE)
    } catch (e: RestClientException) {
        logger.debug("No search results: {}", e.message)
        emptyList()
    }

    private companion object {
        const val MAX_PER_STORE = 4
        val WINDOW: Duration = Duration.ofMinutes(1)
        const val MAX_IN_WINDOW = 40
    }
}

@Tag(name = "Shop")
@RestController
class GameSearchController(private val games: GameSearch) {
    /** Games at Steam and GOG with their pages, for example to link them in the shop. */
    @GetMapping("/games/search")
    fun searchGames(
        @AuthenticationPrincipal user: CurrentUser,
        @RequestParam @Size(min = 2, max = 100) text: String,
    ) = games.search(user.id, text)
}
