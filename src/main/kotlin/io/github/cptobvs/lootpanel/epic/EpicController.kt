package io.github.cptobvs.lootpanel.epic

import io.github.cptobvs.lootpanel.common.BadGatewayException
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.client.RestClientException

@Tag(name = "Results")
@RestController
@RequestMapping("/epic")
class EpicController(private val offers: EpicOffers) {
    /** What Epic gives away right now, and the page where the user claims it. */
    @GetMapping("/free-games")
    fun getEpicGames(): EpicGames = try {
        offers.free()
    } catch (e: RestClientException) {
        throw BadGatewayException("Epic does not answer: ${e.message}")
    }
}
