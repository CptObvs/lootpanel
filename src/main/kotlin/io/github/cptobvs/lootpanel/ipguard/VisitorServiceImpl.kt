package io.github.cptobvs.lootpanel.ipguard

import io.github.cptobvs.lootpanel.common.BoundedMap
import io.github.cptobvs.lootpanel.common.isPublicIp
import io.github.cptobvs.lootpanel.settings.SettingsService
import org.springframework.core.task.AsyncTaskExecutor
import org.springframework.stereotype.Service
import java.time.Clock

/** Remembers visitors in memory only: writing each request to the database would wear it out for nothing. */
@Service
class VisitorServiceImpl(
    private val countries: CountryClient,
    private val applicationTaskExecutor: AsyncTaskExecutor,
    private val clock: Clock,
    private val settings: SettingsService,
) : VisitorService {
    private val visitors = BoundedMap<String, ConnectedIpResponse>(MAX_VISITORS)

    override fun record(ipAddress: String) {
        val isNew = synchronized(visitors) {
            val now = clock.instant()
            val known = visitors[ipAddress]
            visitors[ipAddress] = known?.copy(lastSeen = now, requestCount = known.requestCount + 1)
                ?: ConnectedIpResponse(ipAddress, null, null, firstSeen = now, lastSeen = now, requestCount = 1)
            known == null
        }
        if (isNew && isPublicIp(ipAddress) && settings.get().countryLookup) {
            applicationTaskExecutor.execute { lookUpCountry(ipAddress) }
        }
    }

    override fun list() = synchronized(visitors) { visitors.values.toList() }.sortedByDescending { it.lastSeen }

    private fun lookUpCountry(ipAddress: String) {
        val country = countries.find(ipAddress) ?: return
        synchronized(visitors) {
            visitors.computeIfPresent(ipAddress) { _, visitor ->
                visitor.copy(country = country.country, countryCode = country.countryCode)
            }
        }
    }

    private companion object {
        const val MAX_VISITORS = 1000
    }
}
