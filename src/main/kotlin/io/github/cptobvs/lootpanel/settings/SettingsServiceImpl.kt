package io.github.cptobvs.lootpanel.settings

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class SettingsServiceImpl(private val repository: PanelSettingsRepository) : SettingsService {
    @Transactional(readOnly = true)
    override fun get(): SettingsDto = repository.findById(PanelSettings.ID).orElseThrow().values

    @Transactional
    override fun update(settings: SettingsDto): SettingsDto = repository.save(PanelSettings(settings)).values
}
