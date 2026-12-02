package net.badgersmc.em.application

import net.badgersmc.em.domain.stall.RentTerms
import net.badgersmc.nexus.annotations.Service

/**
 * Supplies the compatibility terms for imports and explicit rent resyncs.
 * Current renewal rates are stored separately on each stall.
 */
@Service
class DefaultRentTermsProvider {
    fun current(): RentTerms = RentTerms.purchasePrice()
}
