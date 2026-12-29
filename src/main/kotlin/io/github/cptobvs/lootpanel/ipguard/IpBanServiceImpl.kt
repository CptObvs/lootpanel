package io.github.cptobvs.lootpanel.ipguard

import io.github.cptobvs.lootpanel.common.BadRequestException
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.common.NotFoundException
import io.github.cptobvs.lootpanel.common.SlidingWindow
import io.github.cptobvs.lootpanel.common.normalizeIp
import io.github.cptobvs.lootpanel.config.AppProperties
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

@Service
class IpBanServiceImpl(
    private val bans: BannedIpRepository,
    private val clock: Clock,
    properties: AppProperties,
) : IpBanService {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val settings = properties.ipGuard
    private val unknownPaths = SlidingWindow(settings.window, settings.unknownPathLimit, clock)

    /** Copy of the table, because every request is checked. */
    private val bannedUntil = ConcurrentHashMap<String, Instant>()

    @EventListener(ApplicationReadyEvent::class)
    @Transactional
    fun load() {
        val now = clock.instant()
        bans.deleteByBannedUntilBefore(now)
        bans.findByBannedUntilAfterOrderByBannedAtDesc(now).forEach { bannedUntil[it.ipAddress] = it.bannedUntil }
    }

    override fun isBanned(ipAddress: String): Boolean {
        val end = bannedUntil[ipAddress] ?: return false
        if (end > clock.instant()) return true
        bannedUntil.remove(ipAddress, end)
        return false
    }

    @Transactional
    override fun recordUnknownPath(ipAddress: String) {
        val count = unknownPaths.add(ipAddress)
        // Later requests of the same burst must not ban it again.
        if (count != settings.unknownPathLimit) return
        save(ipAddress, settings.banDuration, count)
        logger.warn("Banned {} after {} requests for unknown paths", ipAddress, count)
    }

    @Transactional(readOnly = true)
    override fun list() = bans.findByBannedUntilAfterOrderByBannedAtDesc(clock.instant()).map(::BannedIpResponse)

    @Transactional
    override fun ban(ipAddress: String, durationHours: Int, requestedFrom: String): BannedIpResponse {
        val address = normalizeIp(ipAddress) ?: throw BadRequestException("ip_address: is not a valid address")
        if (address == normalizeIp(requestedFrom)) throw ConflictException("This is your own address")
        return BannedIpResponse(save(address, Duration.ofHours(durationHours.toLong()), hitCount = 0))
    }

    @Transactional
    override fun unban(ipAddress: String) {
        val address = normalizeIp(ipAddress) ?: ipAddress
        bannedUntil.remove(address)
        unknownPaths.clear(address)
        if (bans.deleteByIpAddress(address) == 0L) throw NotFoundException("This address is not banned")
    }

    private fun save(address: String, duration: Duration, hitCount: Int): BannedIp {
        val now = clock.instant()
        bans.deleteByIpAddress(address)
        bans.flush()
        unknownPaths.clear(address)
        bannedUntil[address] = now + duration
        return bans.save(BannedIp(address, now, now + duration, hitCount))
    }
}
