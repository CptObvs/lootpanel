package io.github.cptobvs.lootpanel.instance

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.common.NamedValue
import jakarta.persistence.Embeddable
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min

private const val MAX_POINTS = 10_000_000L

/** Which streamers a points miner watches when more than two are live. */
enum class StreamerPriority(
    @get:JsonValue override val value: String,
) : NamedValue {
    LIST_ORDER("list_order"),
    FEWEST_POINTS("fewest_points"),
    MOST_POINTS("most_points"),
}

enum class BetStrategy(
    @get:JsonValue override val value: String,
) : NamedValue {
    /** The majority, or the higher odds when the viewers are divided. */
    SMART("smart"),
    MOST_VOTED("most_voted"),
    HIGH_ODDS("high_odds"),

    /** What the viewer with the highest bet has chosen. */
    TOP_BETTOR("top_bettor"),
}

/** What the owner of a points miner can choose. The API uses the same form. */
@Embeddable
data class PointsSettings(
    @Enumerated(EnumType.STRING) val priority: StreamerPriority = StreamerPriority.LIST_ORDER,
    /** Before the priority: channels that the owner has subscribed to give more points. */
    val subscribedFirst: Boolean = false,
    /** Run only while one of the streamers is live. */
    val liveOnly: Boolean = true,
    /** Use the small miner of LootPanel, which neither bets nor joins the chat or supports community goals. */
    val lightweight: Boolean = false,
    val claimDrops: Boolean = true,
    val followRaids: Boolean = true,
    val joinChat: Boolean = true,
    /** Spends channel points on the goals of a streamer. */
    val communityGoals: Boolean = false,
    val predictions: Boolean = false,
    @Enumerated(EnumType.STRING) val betStrategy: BetStrategy = BetStrategy.SMART,
    /** Share of the channel points for one bet. */
    @field:Min(1) @field:Max(100) val betPercent: Int = 5,
    @field:Min(10) @field:Max(MAX_POINTS) val betMaxPoints: Int = 50_000,
    /** No bets with fewer channel points than this. */
    @field:Min(0) @field:Max(MAX_POINTS) val betMinBalance: Int = 20_000,
    /** No bets on predictions with more participants than this. Null for no limit. */
    @field:Min(1) @field:Max(MAX_POINTS) val betMaxUsers: Int? = 800,
)
