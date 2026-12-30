package io.github.cptobvs.lootpanel.shop

import io.github.cptobvs.lootpanel.user.CurrentUser
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Shop")
@RestController
@RequestMapping("/shop")
class ShopController(private val shop: ShopService) {
    @GetMapping
    fun getShop(
        @AuthenticationPrincipal user: CurrentUser,
    ) = shop.shop(user.id)

    /** The answer contains the key. It also stays in the list of purchases. */
    @PostMapping("/rewards/{id}/buy")
    @ResponseStatus(HttpStatus.CREATED)
    fun buyReward(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
        @RequestBody request: BuyRequest,
    ) = shop.buy(user.id, id, request)

    /** Offer something to the others. It appears once an admin has approved it. */
    @PostMapping("/offers")
    @ResponseStatus(HttpStatus.CREATED)
    fun offerReward(
        @AuthenticationPrincipal user: CurrentUser,
        @Valid @RequestBody request: OfferRequest,
    ) = shop.offer(user.id, request)

    @DeleteMapping("/offers/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun withdrawOffer(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) = shop.withdraw(user.id, id)

    @PostMapping("/flairs")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun buyFlair(
        @AuthenticationPrincipal user: CurrentUser,
        @RequestBody request: BuyFlairRequest,
    ) = shop.buyFlair(user.id, request.flair)

    @PutMapping("/flair")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun wearFlair(
        @AuthenticationPrincipal user: CurrentUser,
        @RequestBody request: WearRequest,
    ) = shop.wear(user.id, request.flair)
}
