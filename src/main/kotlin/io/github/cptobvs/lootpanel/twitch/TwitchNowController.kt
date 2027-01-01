package io.github.cptobvs.lootpanel.twitch

import io.github.cptobvs.lootpanel.user.CurrentUser
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Twitch")
@RestController
@RequestMapping("/instances/{id}")
class TwitchNowController(private val twitch: TwitchNowService) {
    /** Which streams a Twitch bot is watching, and the drops that it gets there. */
    @GetMapping("/now")
    fun getNow(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) = twitch.now(id, user)

    /** Let a drops miner watch another channel, or choose again by itself. */
    @PutMapping("/channel")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun watchChannel(
        @PathVariable id: String,
        @RequestBody request: ChannelRequest,
        @AuthenticationPrincipal user: CurrentUser,
    ) = twitch.watch(id, request, user)
}
