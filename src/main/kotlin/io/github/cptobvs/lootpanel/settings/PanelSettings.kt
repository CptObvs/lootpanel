package io.github.cptobvs.lootpanel.settings

import jakarta.persistence.Embedded
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository

/** The only row of its table. */
@Entity
@Table(name = "panel_settings")
class PanelSettings(
    @Embedded var values: SettingsDto,
) {
    @Id
    private var id: Int = ID

    companion object {
        const val ID = 1
    }
}

interface PanelSettingsRepository : JpaRepository<PanelSettings, Int>
