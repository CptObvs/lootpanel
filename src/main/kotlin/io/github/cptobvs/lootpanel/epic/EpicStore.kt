package io.github.cptobvs.lootpanel.epic

import io.github.cptobvs.lootpanel.bot.GameStore
import io.github.cptobvs.lootpanel.instance.ClaimSettings
import io.github.cptobvs.lootpanel.store.AddressLogin
import io.github.cptobvs.lootpanel.store.ClaimAnswer
import io.github.cptobvs.lootpanel.store.ClaimDetail
import io.github.cptobvs.lootpanel.store.ConfirmedLogin
import io.github.cptobvs.lootpanel.store.OwnStore
import io.github.cptobvs.lootpanel.store.PendingLogin
import io.github.cptobvs.lootpanel.store.StoreAccount
import io.github.cptobvs.lootpanel.store.StoreLogin
import io.github.cptobvs.lootpanel.store.StoreOffer
import io.github.cptobvs.lootpanel.store.StoreSession
import io.github.cptobvs.lootpanel.store.StoreVisit
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClientException
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.readValue
import java.time.Duration

/** Claims like the launcher of Epic. */
@Component
class EpicStore(
    private val offers: EpicOffers,
    private val client: EpicClient,
    private val json: JsonMapper,
) : OwnStore {
    private val logger = LoggerFactory.getLogger(javaClass)

    override val store = GameStore.EPIC
    override val redirect = EpicClient.REDIRECT

    /** Epic does not promise the login with a code, so the other one stays as a replacement. */
    override fun startLogin(): PendingLogin = try {
        val code = client.requestCode()
        val key = LoginKey()
        // Epic tells it only once, but what follows may fail for a moment.
        var confirmed: String? = null
        ConfirmedLogin({ code.url }, ASK_PAUSE) {
            confirmed = confirmed ?: client.confirm(code)
            confirmed?.let { client.exchange(it, key).toLogin() }
        }
    } catch (e: RestClientException) {
        logger.warn("Epic has no code for a login: {}", e.javaClass.simpleName)
        startAddressLogin()
    }

    private fun startAddressLogin(): AddressLogin {
        val state = randomText(STATE_BYTES)
        val verifier = randomText(VERIFIER_BYTES)
        val key = LoginKey()
        return AddressLogin(client.loginUrl(state, verifier), state) { code ->
            client.login(code, verifier, key).toLogin()
        }
    }

    private fun EpicTokens.toLogin(): StoreLogin {
        val profile = client.profile(accountId, session)
        return StoreLogin(accountId, profile.displayName, profile.country, toSession())
    }

    override fun renew(session: String) = client.renew(json.readValue(session)).toSession()

    private fun EpicTokens.toSession() = StoreSession(json.writeValueAsString(session), renewAt)

    override fun logOut(session: String) = client.logOut(json.readValue(session))

    override fun claimUrls() = offers.claimUrls()

    override fun offersFor(account: StoreAccount, wanted: ClaimSettings): List<StoreOffer> = offers.claimable()
        .plus(if (wanted.epicAndroid) offers.android(account.country) else emptyList())
        .plus(if (wanted.epicIos) offers.ios(account.country) else emptyList())
        .plus(if (wanted.epicDiscounts) offers.discounts(account.country) else emptyList())
        .distinctBy(StoreOffer::id)

    override fun visit(account: StoreAccount, session: String): StoreVisit = Visit(account, json.readValue(session))

    private inner class Visit(private val account: StoreAccount, private val session: EpicSession) : StoreVisit {
        private val before by lazy(::library)
        private val details = mutableMapOf<String, EpicOfferDetails>()

        private fun library() = client.library(account.accountId, session)

        private fun detailsOf(offer: StoreOffer) =
            details.getOrPut(offer.id) { client.details(offer, account.country) }

        /** An edition only counts with everything in it, not because the user has the game already. */
        private fun Set<EpicItem>.contain(offer: StoreOffer): Boolean {
            val items = detailsOf(offer).items
            return EpicItem(offer.namespace, offer.id) in this || (items.isNotEmpty() && containsAll(items))
        }

        override fun had(offer: StoreOffer) = before.contain(offer)

        override fun isFree(offer: StoreOffer) = detailsOf(offer).isFree

        override fun has(offer: StoreOffer): Boolean {
            val now = library()
            return now.contain(offer) || detailsOf(offer).items.any { it in now && it !in before }
        }

        override fun claim(offer: StoreOffer): ClaimAnswer =
            when (val answer = client.claim(account.accountId, session, offer)) {
                "SUCCESS" -> {
                    ClaimAnswer.Accepted
                }

                "REACHED_PURCHASE_LIMIT" -> {
                    ClaimAnswer.AlreadyOwned
                }

                else -> {
                    logger.info("Epic answers {} for {}", answer, offer.title)
                    val detail = REASONS.entries.find { it.key in answer }?.value
                    ClaimAnswer.Refused(detail ?: ClaimDetail.BLOCKED)
                }
            }
    }

    private companion object {
        const val STATE_BYTES = 24
        const val VERIFIER_BYTES = 48

        /** Epic wants it that way. */
        val ASK_PAUSE: Duration = Duration.ofSeconds(10)

        /** Parts of what Epic answers. */
        val REASONS = mapOf(
            "CAPTCHA" to ClaimDetail.CAPTCHA,
            "CHECKOUT" to ClaimDetail.CHECKOUT,
            "PREREQUISITE" to ClaimDetail.BASE_GAME,
            "EULA" to ClaimDetail.TERMS,
        )
    }
}
