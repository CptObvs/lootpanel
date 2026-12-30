package io.github.cptobvs.lootpanel.store

import io.github.cptobvs.lootpanel.bot.GameStore
import io.github.cptobvs.lootpanel.instance.Instance
import org.springframework.stereotype.Component

/** Decides where a games bot needs its browser. At its other stores LootPanel claims itself. */
@Component
class BrowserStores(private val accounts: StoreRepository) {
    /** Never Epic, because nearly every visit there ends at a captcha. */
    operator fun get(bot: Instance): List<GameStore> {
        if (bot.stores.isEmpty()) return emptyList()
        val connected = accounts.findAll(bot.id).map(StoreAccount::store)
        // Whoever has logged in with the browser before may keep that.
        return (bot.stores - GameStore.EPIC)
            .filter { it !in connected && (it.needsBrowser || it in bot.signedInStores) }
    }
}
