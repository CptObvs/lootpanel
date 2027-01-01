package io.github.cptobvs.lootpanel.steam

import io.github.cptobvs.lootpanel.bot.GameStore
import io.github.cptobvs.lootpanel.instance.ClaimSettings
import io.github.cptobvs.lootpanel.store.ClaimAnswer
import io.github.cptobvs.lootpanel.store.ConfirmedLogin
import io.github.cptobvs.lootpanel.store.OwnStore
import io.github.cptobvs.lootpanel.store.StoreAccount
import io.github.cptobvs.lootpanel.store.StoreLogin
import io.github.cptobvs.lootpanel.store.StoreLoginEnded
import io.github.cptobvs.lootpanel.store.StoreOffer
import io.github.cptobvs.lootpanel.store.StoreSession
import io.github.cptobvs.lootpanel.store.StoreVisit
import org.springframework.stereotype.Component
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.readValue
import java.time.Clock
import java.time.Duration

/** Claims what is free for a while in the shop of Steam, with a login that the user confirms in the Steam app. */
@Component
class SteamStore(
    private val offers: SteamOffers,
    private val client: SteamStoreClient,
    private val json: JsonMapper,
    private val clock: Clock,
) : OwnStore {
    override val store = GameStore.STEAM

    /** Never used, because the user does not bring back an address. */
    override val redirect = ""

    override fun startLogin(): ConfirmedLogin {
        val code = client.startLogin()
        return ConfirmedLogin(code::url, ASK_PAUSE) {
            client.confirm(code)?.let { (session, name) ->
                StoreLogin(session.accountId, name.ifEmpty { store.logName }, COUNTRY, session.toSession())
            }
        }
    }

    /** Steam has nothing to renew here, so this only notices the end. */
    override fun renew(session: String): StoreSession {
        val current = json.readValue<SteamSession>(session)
        if (current.endsAt <= clock.instant()) throw StoreLoginEnded("too old")
        return current.toSession()
    }

    private fun SteamSession.toSession() =
        StoreSession(json.writeValueAsString(this), minOf(endsAt, clock.instant() + LOOK_AGAIN))

    /** Steam has no address for it. The user can end it in the Steam app. */
    override fun logOut(session: String) = Unit

    override fun claimUrls() =
        offers.free().associate { it.title to "https://store.steampowered.com/app/${it.appId}" }

    override fun offersFor(account: StoreAccount, wanted: ClaimSettings) =
        offers.free().filter { wanted.steamDlcs || !it.isExtra }.map {
            StoreOffer(it.title, it.packageId.toString(), clock.instant() + UNKNOWN_END, isExtra = it.isExtra)
        }

    override fun visit(account: StoreAccount, session: String): StoreVisit = Visit(json.readValue(session))

    private inner class Visit(private val session: SteamSession) : StoreVisit {
        /** Only if there is something to do, because it is a login each time. */
        private val visit by lazy { client.open(session) }
        private val before by lazy { client.library(visit) }

        private fun SteamLibrary.contain(offer: StoreOffer) =
            offer.id.toLong() in packages || find(offer)?.let { it.appId in apps } == true

        private fun find(offer: StoreOffer) = offers.free().find { it.packageId == offer.id.toLong() }

        override fun had(offer: StoreOffer) = before.contain(offer)

        override fun has(offer: StoreOffer) = client.library(visit).contain(offer)

        /** Steam only adds free packages this way, it never sells one. */
        override fun isFree(offer: StoreOffer) = find(offer) != null

        override fun claim(offer: StoreOffer): ClaimAnswer {
            client.claim(visit, offer.id.toLong())
            return ClaimAnswer.Accepted
        }
    }

    private companion object {
        const val COUNTRY = "DE"
        val ASK_PAUSE: Duration = Duration.ofSeconds(5)

        /** Steam often does not tell it. Far enough that nobody is told to hurry. */
        val UNKNOWN_END: Duration = Duration.ofDays(7)
        val LOOK_AGAIN: Duration = Duration.ofDays(1)
    }
}
