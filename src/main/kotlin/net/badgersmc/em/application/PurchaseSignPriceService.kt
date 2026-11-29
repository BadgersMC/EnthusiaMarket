package net.badgersmc.em.application

import net.badgersmc.em.domain.sign.PurchaseSign
import net.badgersmc.em.domain.sign.PurchaseSignRepository
import net.badgersmc.em.domain.stall.StallId
import net.badgersmc.em.domain.stall.StallRepository
import net.badgersmc.nexus.annotations.Service

/** Applies a complete, prevalidated purchase-price sheet without partial writes. */
@Service
class PurchaseSignPriceService(
    private val stalls: StallRepository,
    private val signs: PurchaseSignRepository,
) {
    fun apply(prices: Map<StallId, Long>): List<PurchaseSign> {
        require(prices.isNotEmpty()) { "Price sheet must not be empty" }
        require(prices.values.all { it > 0 }) { "All prices must be positive whole Raw Gold amounts" }
        val registeredStalls = stalls.all().map { it.id }.toSet()
        require(prices.keys == registeredStalls) {
            val missing = registeredStalls - prices.keys
            val extra = prices.keys - registeredStalls
            "Price sheet must match all registered stalls (missing=$missing, unknown=$extra)"
        }
        return signs.updatePrices(prices)
    }
}
