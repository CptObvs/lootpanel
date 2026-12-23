package io.github.cptobvs.lootpanel.ipguard

import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.servlet.http.HttpServletRequest
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Admin")
@RestController
@RequestMapping("/admin")
class IpGuardController(private val bans: IpBanService, private val visitors: VisitorService) {
    @GetMapping("/banned-ips")
    fun listBannedIps() = bans.list()

    @PostMapping("/banned-ips")
    @ResponseStatus(HttpStatus.CREATED)
    fun banIp(
        @Valid @RequestBody body: BanRequest,
        request: HttpServletRequest,
    ) =
        bans.ban(body.ipAddress, body.durationHours, requestedFrom = request.remoteAddr)

    @DeleteMapping("/banned-ips/{ip}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun unbanIp(
        @PathVariable ip: String,
    ) = bans.unban(ip)

    @GetMapping("/connected-ips")
    fun listConnectedIps() = visitors.list()
}
