package io.github.cptobvs.lootpanel.settings

import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import java.time.LocalTime

/** The only row of its table. */
@Entity
@Table(name = "panel_settings")
class PanelSettings(
    var maxBotsPerUser: Int,
    /** Null for no limit. */
    var botMemoryMegabytes: Int?,
    /** After how many days a bot stops by itself. Null for never. */
    var botRuntimeDays: Int?,
    var gamesIntervalHours: Int,
    /** When new bots look for games. Null for the interval. */
    var gamesDailyAt: LocalTime?,
    /** Restart bots by themselves when the nightly check has downloaded a newer image. */
    var restartOutdatedBots: Boolean,
    var backupsToKeep: Int,
    /** Sends visitor addresses to ipwho.is. */
    var countryLookup: Boolean,
) {
    @Id
    private var id: Int = ID

    companion object {
        const val ID = 1
    }
}

interface PanelSettingsRepository : JpaRepository<PanelSettings, Int>
