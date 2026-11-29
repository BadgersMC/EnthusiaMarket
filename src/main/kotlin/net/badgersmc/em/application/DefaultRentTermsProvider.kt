package net.badgersmc.em.application

import net.badgersmc.em.config.EnthusiaMarketConfig
import net.badgersmc.em.domain.stall.RentTerms
import net.badgersmc.nexus.annotations.Service

/**
 * Provider for the acquisition-price rent policy.
 *
 * Formula and flat values remain readable for existing database rows, but daily
 * rent and renewal charges now equal each stall's persisted acquisition price.
 * The provider returns the new policy for imports and explicit rent resyncs.
 */
@Service
class DefaultRentTermsProvider {
    fun current(): RentTerms = RentTerms.purchasePrice()
}
