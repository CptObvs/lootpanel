package io.github.cptobvs.lootpanel.shop

import io.swagger.v3.oas.annotations.tags.Tag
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
@RequestMapping("/admin/shop")
class ShopAdminController(private val shop: ShopService) {
    /** All rewards and the latest purchases, without the keys. */
    @GetMapping
    fun getShopOverview() = shop.overview()

    @PostMapping("/rewards")
    @ResponseStatus(HttpStatus.CREATED)
    fun addReward(
        @Valid @RequestBody request: RewardRequest,
    ) = shop.add(request)

    @PostMapping("/rewards/{id}/items")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun restockReward(
        @PathVariable id: String,
        @Valid @RequestBody request: RestockRequest,
    ) = shop.restock(id, request.items)

    @PostMapping("/rewards/{id}/approve")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun approveReward(
        @PathVariable id: String,
    ) = shop.approve(id)

    @DeleteMapping("/rewards/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun deleteReward(
        @PathVariable id: String,
    ) = shop.delete(id)

    @PostMapping("/purchases/{id}/refund")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun refundPurchase(
        @PathVariable id: String,
    ) = shop.refund(id)
}
