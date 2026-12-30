package io.github.cptobvs.lootpanel.steam

import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.notification.GamesClaimed
import io.github.cptobvs.lootpanel.notification.UserNotification
import io.github.cptobvs.lootpanel.results.GameState
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration

/** Lets a Steam bot add what is free to the library of its owner, who chooses whether it does. */
@Component
class SteamClaimer(
    private val offers: SteamOffers,
    private val client: SteamClient,
    private val claims: SteamClaimRepository,
    private val events: ApplicationEventPublisher,
    private val clock: Clock,
) {
    /** One at a time, because Steam only allows some requests per hour and all bots wait for the answer. */
    fun claimNext(instance: Instance) {
        val settings = instance.steamSettings ?: return
        if (!settings.claimGames && !settings.claimExtras) return
        val now = clock.instant()
        val tries = claims.findTries(instance.id)
        val offer = offers.free()
            .filter { if (it.isExtra) settings.claimExtras else settings.claimGames }
            .find { offer ->
                val last = tries[offer.packageId]
                last == null || (last.state == GameState.OPEN && last.at < now - RETRY)
            } ?: return
        // Saved first: if the bot answers too late, the next try finds the game in the library.
        claims.save(instance.id, SteamClaim(offer, GameState.OPEN, NO_ANSWER, now))
        val answer = client.addToLibrary(instance, offer.packageId)
        val state = when {
            OWNED !in answer -> if (ADDED in answer) GameState.CLAIMED else GameState.OPEN
            tries[offer.packageId] == null -> GameState.OWNED
            else -> GameState.CLAIMED
        }
        claims.save(instance.id, SteamClaim(offer, state, answer, now))
        if (state == GameState.CLAIMED) {
            events.publishEvent(UserNotification(instance.userId, GamesClaimed(listOf(offer.title)), instance.id))
        }
    }

    private companion object {
        /** A DLC needs its game, which the owner may get in the meantime. */
        val RETRY: Duration = Duration.ofHours(6)
        const val NO_ANSWER = "no answer"
        const val ADDED = "OK/"
        const val OWNED = "AlreadyPurchased"
    }
}
