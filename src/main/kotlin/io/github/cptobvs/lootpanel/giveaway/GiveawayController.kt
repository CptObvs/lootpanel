package io.github.cptobvs.lootpanel.giveaway

import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Results")
@RestController
@RequestMapping("/giveaways")
class GiveawayController(private val giveaways: Giveaways) {
    /** Games and extras that any store gives away right now, for everyone without a bot for it. Source: GamerPower.com */
    @GetMapping
    fun getGiveaways(): List<Giveaway> = giveaways.all()
}
