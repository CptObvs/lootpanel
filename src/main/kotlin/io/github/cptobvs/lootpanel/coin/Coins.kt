package io.github.cptobvs.lootpanel.coin

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.common.NamedValue
import io.github.cptobvs.lootpanel.config.AppProperties
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.LocalDate

/** What coins come from or go to. */
enum class CoinSource(
    @get:JsonValue override val value: String,
) : NamedValue {
    /** Bots that are on. */
    BOTS("bots"),

    /** Extra for bots that only run when it is worth it. */
    SAVING("saving"),
    LOOT("loot"),
    CHEST("chest"),

    /** Games that are gone. Old entries still have them. */
    ACID_MINE("acid_mine"),
    PLAYING("playing"),

    /** What the mine brings every hour. */
    MINE("mine"),

    /** Drops and bosses there. */
    MINE_FIND("mine_find"),

    /** For reaching a depth there for the first time. */
    MINE_REWARD("mine_reward"),

    /** For a finished layer of the shaft of all users. */
    SHARED("shared"),

    /** Put into that shaft. */
    SHARED_HELP("shared_help"),
    ROULETTE("roulette"),
    BLACKJACK("blackjack"),
    SHOP("shop"),

    /** Rewards sold to others. */
    SALES("sales"),

    /** From an admin. */
    GIFT("gift"),
}

data class CoinChange(val day: LocalDate, val source: CoinSource, val amount: Long)

/** The balances. They can never fall below zero. */
@Component
class Coins(private val jdbc: JdbcClient, private val properties: AppProperties, private val clock: Clock) {
    fun balance(userId: String): Long =
        jdbc.sql("SELECT coins FROM users WHERE id = ?").param(userId).query(Long::class.java).single()

    /** By the id of the user. */
    fun balances(): Map<String, Long> = jdbc.sql("SELECT id, coins FROM users")
        .query { row, _ -> row.getString("id") to row.getLong("coins") }.list().toMap()

    @Transactional
    fun add(userId: String, source: CoinSource, amount: Long) {
        require(amount >= 0)
        if (amount > 0) change(userId, source, amount)
    }

    /** Also makes other changes for this user wait until the end of the transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    fun spend(userId: String, source: CoinSource, amount: Long) {
        require(amount > 0)
        if (!change(userId, source, -amount)) throw ConflictException("You do not have enough coins")
    }

    /** Takes up to [amount] back, but not more than there is. */
    @Transactional
    fun takeBack(userId: String, source: CoinSource, amount: Long) {
        val there = jdbc.sql("SELECT coins FROM users WHERE id = ? FOR UPDATE").param(userId)
            .query(Long::class.java).single()
        val taken = minOf(there, amount)
        if (taken > 0) change(userId, source, -taken)
    }

    fun changesSince(userId: String, day: LocalDate): List<CoinChange> =
        jdbc.sql("SELECT day, source, amount FROM coin_changes WHERE user_id = ? AND day >= ? ORDER BY day")
            .params(userId, day)
            .query { row, _ ->
                CoinChange(
                    day = row.getObject("day", LocalDate::class.java),
                    source = CoinSource.valueOf(row.getString("source")),
                    amount = row.getLong("amount"),
                )
            }
            .list()

    fun today(): LocalDate = LocalDate.ofInstant(clock.instant(), properties.bots.timezone)

    private fun change(userId: String, source: CoinSource, amount: Long): Boolean {
        val isEnough = jdbc.sql("UPDATE users SET coins = coins + :amount WHERE id = :id AND coins + :amount >= 0")
            .param("amount", amount).param("id", userId).update() > 0
        if (!isEnough) return false
        val day = today()
        jdbc.sql("INSERT INTO coin_changes (user_id, day, source, amount) VALUES (?, ?, ?, 0) ON CONFLICT DO NOTHING")
            .params(userId, day, source.name).update()
        jdbc.sql("UPDATE coin_changes SET amount = amount + ? WHERE user_id = ? AND day = ? AND source = ?")
            .params(amount, userId, day, source.name).update()
        return true
    }
}
