package io.github.cptobvs.lootpanel.gog

import io.github.cptobvs.lootpanel.bot.GameStore
import io.github.cptobvs.lootpanel.store.AddressLogin
import io.github.cptobvs.lootpanel.store.ClaimAnswer
import io.github.cptobvs.lootpanel.store.ClaimDetail
import io.github.cptobvs.lootpanel.store.FreeOffer
import io.github.cptobvs.lootpanel.store.OwnStore
import io.github.cptobvs.lootpanel.store.Remembered
import io.github.cptobvs.lootpanel.store.StoreAccount
import io.github.cptobvs.lootpanel.store.StoreLogin
import io.github.cptobvs.lootpanel.store.StoreLoginEnded
import io.github.cptobvs.lootpanel.store.StoreOffer
import io.github.cptobvs.lootpanel.store.StoreOffers
import io.github.cptobvs.lootpanel.store.StoreSession
import io.github.cptobvs.lootpanel.store.StoreVisit
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.HttpClientErrorException.TooManyRequests
import org.springframework.web.client.HttpClientErrorException.Unauthorized
import org.springframework.web.client.RestClientException
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.readValue
import java.time.Clock
import java.time.Duration

/** Claims the giveaways of GOG with the login of GOG Galaxy. */
@Component
class GogStore(private val client: GogClient, private val json: JsonMapper, private val clock: Clock) : OwnStore {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val known = Remembered(clock, client::giveaway)

    override val store = GameStore.GOG
    override val redirect = GogClient.REDIRECT

    override fun startLogin() = AddressLogin(client.loginUrl, state = null) { code ->
        val tokens = client.login(code)
        val user = client.user(tokens.accessToken)
        val id = user.id?.takeIf { user.isLoggedIn } ?: throw StoreLoginEnded("not logged in")
        StoreLogin(id, user.username ?: store.logName, user.country ?: COUNTRY, tokens.toSession())
    }

    override fun renew(session: String) = client.renew(tokens(session).refreshToken).toSession()

    private fun GogTokens.toSession() =
        StoreSession(json.writeValueAsString(this), clock.instant() + Duration.ofSeconds(expiresIn / 2))

    private fun tokens(session: String) = json.readValue<GogTokens>(session)

    /** GOG has no address for it. The login ends by itself once nobody renews it. */
    override fun logOut(session: String) = Unit

    private fun giveaway() = known.get()?.takeIf { it.endsAt > clock.instant() }

    override fun offers(): StoreOffers {
        val game = giveaway() ?: return StoreOffers(emptyList(), claimUrl = null)
        return StoreOffers(listOf(FreeOffer(game.title, game.endsAt)), claimUrl = "https://www.gog.com/#giveaway")
    }

    override fun offersFor(account: StoreAccount) =
        listOfNotNull(giveaway()).map { StoreOffer(it.title, it.id, it.endsAt) }

    override fun visit(account: StoreAccount, session: String): StoreVisit = Visit(tokens(session).accessToken)

    private inner class Visit(private val token: String) : StoreVisit {
        override fun had(offer: StoreOffer) = has(offer)

        override fun has(offer: StoreOffer) = isClaimed() || offer.id in library()

        /** Claiming tells more if GOG refuses the token here. */
        private fun isClaimed() = try {
            client.isClaimed(token)
        } catch (e: HttpClientErrorException) {
            if (e is TooManyRequests) throw e
            false
        }

        /** GOG also says when somebody already has the game, so this may fail. */
        private fun library() = try {
            client.library(token)
        } catch (e: RestClientException) {
            logger.info("GOG does not show a library: {}", e.javaClass.simpleName)
            emptySet()
        }

        /** GOG has no price here, and a giveaway never costs anything. */
        override fun isFree(offer: StoreOffer) = true

        override fun claim(offer: StoreOffer): ClaimAnswer {
            val message = try {
                client.claim(token)
            } catch (e: Unauthorized) {
                // Either the token is too old, or GOG does not let Galaxy claim.
                if (!client.user(token).isLoggedIn) throw e
                "refuses the token"
            }
            return when {
                message == null -> {
                    ClaimAnswer.Accepted
                }

                "already" in message.lowercase() -> {
                    ClaimAnswer.AlreadyOwned
                }

                else -> {
                    logger.info("GOG answers for {}: {}", offer.title, message.filter(::isHarmless).take(MAX_ANSWER))
                    ClaimAnswer.Refused(ClaimDetail.BLOCKED)
                }
            }
        }

        private fun isHarmless(char: Char) = char.isLetter() || char == ' '
    }

    private companion object {
        const val COUNTRY = "DE"
        const val MAX_ANSWER = 100
    }
}
