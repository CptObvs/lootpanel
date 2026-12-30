package io.github.cptobvs.lootpanel.instance

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.common.NamedValue
import jakarta.persistence.Embeddable
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated

/** What a Kick miner does with drops of games whose account is not linked. The names are those of Lurkloot. */
enum class UnlinkedCampaigns(
    @get:JsonValue override val value: String,
) : NamedValue {
    INCLUDE("include"),
    LAST("last"),
    SKIP("skip"),
}

/** What else the owner of a Kick miner can choose. The API uses the same form. */
@Embeddable
data class KickSettings(
    @Enumerated(EnumType.STRING) val unlinkedCampaigns: UnlinkedCampaigns = UnlinkedCampaigns.INCLUDE,
    /** Leave out drops that need a paid subscription. */
    val skipSubscriptions: Boolean = false,
    /** Collect Kick's daily rewards for watching. */
    val claimChallenges: Boolean = true,
)
