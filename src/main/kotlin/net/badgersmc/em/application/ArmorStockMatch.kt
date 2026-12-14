package net.badgersmc.em.application

import io.papermc.paper.datacomponent.DataComponentTypes.REPAIR_COST
import org.bukkit.inventory.ItemStack

/** Matches outgoing armor while preserving the components of the actual item delivered. */
internal object ArmorStockMatch {
    private val ignoredComponents = setOf(REPAIR_COST)

    fun matcher(template: ItemStack): (ItemStack) -> Boolean {
        val normalizedTemplate by lazy(LazyThreadSafetyMode.NONE) { StockCustomData.withoutEmpty(template) }
        return { candidate ->
            candidate.type == template.type &&
                (matches(candidate, template) || matchesWithEmptyDataRemoved(candidate, template, normalizedTemplate))
        }
    }

    private fun matches(candidate: ItemStack, template: ItemStack): Boolean =
        ItemStackMatch.isSimilarIgnoringDamageNullZero(candidate, template) ||
            candidate.matchesWithoutData(template, ignoredComponents, true)

    private fun matchesWithEmptyDataRemoved(
        candidate: ItemStack,
        template: ItemStack,
        normalizedTemplate: ItemStack,
    ): Boolean {
        val normalizedCandidate = StockCustomData.withoutEmpty(candidate)
        return (normalizedCandidate !== candidate || normalizedTemplate !== template) &&
            matches(normalizedCandidate, normalizedTemplate)
    }
}
