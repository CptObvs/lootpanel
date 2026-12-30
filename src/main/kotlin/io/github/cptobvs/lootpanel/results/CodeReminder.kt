package io.github.cptobvs.lootpanel.results

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceRepository
import io.github.cptobvs.lootpanel.notification.CodesWaiting
import io.github.cptobvs.lootpanel.notification.NotificationKind
import io.github.cptobvs.lootpanel.notification.NotificationService
import io.github.cptobvs.lootpanel.notification.UserNotification
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionTemplate
import java.time.Clock
import java.time.Duration

/** Reminds users once of each code that they have not ticked off after some days, because codes can expire. */
@Component
class CodeReminder(
    private val instances: InstanceRepository,
    private val reader: GamesReader,
    private val codes: RedeemedCodeRepository,
    private val notifications: NotificationService,
    private val events: ApplicationEventPublisher,
    private val transaction: TransactionTemplate,
    private val clock: Clock,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @Scheduled(cron = "\${app.code-reminder.cron}", zone = "\${app.bots.timezone}")
    fun remind() {
        instances.findByType(BotType.GAMES).forEach { bot ->
            try {
                remind(bot)
            } catch (e: Exception) {
                // What a bot writes must not stop the reminders of the others.
                logger.warn("Could not check the codes of bot {}", bot.id, e)
            }
        }
    }

    private fun remind(bot: Instance) {
        // Otherwise the only reminder would be lost.
        if (!notifications.reaches(bot.userId, NotificationKind.CODES)) return
        val now = clock.instant()
        val redeemed = codes.findAll(bot.id)
        val open = reader.read(bot.id).games
            .filter { it.code != null && it.code !in redeemed && it.time?.isBefore(now - patienceFor(it)) == true }
        val waiting = transaction.execute { open.filter { codes.addReminder(bot.id, it.code!!) } }.orEmpty()
        if (waiting.isNotEmpty()) {
            events.publishEvent(UserNotification(bot.userId, CodesWaiting(waiting.map(FreeGame::title)), bot.id))
        }
    }

    private fun patienceFor(game: FreeGame) = if (game.redeemOn == LEGACY_GAMES) SHORT_PATIENCE else PATIENCE

    private companion object {
        val PATIENCE: Duration = Duration.ofDays(3)

        /** Their codes expire within days. */
        val SHORT_PATIENCE: Duration = Duration.ofDays(1)
    }
}
