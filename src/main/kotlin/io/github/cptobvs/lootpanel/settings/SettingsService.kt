package io.github.cptobvs.lootpanel.settings

/** What admins can change while LootPanel is running. Everything else is in the .env file. */
interface SettingsService {
    fun get(): SettingsDto

    fun update(settings: SettingsDto): SettingsDto
}
