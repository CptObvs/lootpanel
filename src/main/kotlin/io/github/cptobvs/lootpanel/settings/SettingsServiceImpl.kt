package io.github.cptobvs.lootpanel.settings

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class SettingsServiceImpl(private val repository: PanelSettingsRepository) : SettingsService {
    @Transactional(readOnly = true)
    override fun get(): SettingsDto = repository.findById(PanelSettings.ID).orElseThrow().toDto()

    @Transactional
    override fun update(settings: SettingsDto): SettingsDto = repository.save(settings.toEntity()).toDto()

    private fun PanelSettings.toDto() = SettingsDto(
        maxBotsPerUser = maxBotsPerUser,
        botMemoryMegabytes = botMemoryMegabytes,
        botRuntimeDays = botRuntimeDays,
        gamesIntervalHours = gamesIntervalHours,
        gamesDailyAt = gamesDailyAt,
        restartOutdatedBots = restartOutdatedBots,
        backupsToKeep = backupsToKeep,
        countryLookup = countryLookup,
    )

    private fun SettingsDto.toEntity() = PanelSettings(
        maxBotsPerUser = maxBotsPerUser,
        botMemoryMegabytes = botMemoryMegabytes,
        botRuntimeDays = botRuntimeDays,
        gamesIntervalHours = gamesIntervalHours,
        gamesDailyAt = gamesDailyAt,
        restartOutdatedBots = restartOutdatedBots,
        backupsToKeep = backupsToKeep,
        countryLookup = countryLookup,
    )
}
