package net.badgersmc.em.application

import io.papermc.paper.datacomponent.DataComponentTypes.REPAIR_COST
import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack

/** Matches outgoing armor while preserving the components of the actual item delivered. */
internal object ArmorStockMatch {
    private val ignoredComponents = setOf(REPAIR_COST)
    private val customDataKey = NamespacedKey.minecraft("custom_data")

    fun matcher(template: ItemStack): (ItemStack) -> Boolean {
        val normalizedTemplate = lazy(LazyThreadSafetyMode.NONE) { withoutEmptyCustomData(template) }
        return { candidate -> matchesCandidate(candidate, template, normalizedTemplate) }
    }

    private fun matchesCandidate(candidate: ItemStack, template: ItemStack, normalizedTemplate: Lazy<ItemStack>): Boolean {
        if (candidate.type != template.type) return false
        return matches(candidate, template) || matchesWithEmptyDataRemoved(candidate, template, normalizedTemplate.value)
    }

    private fun matches(candidate: ItemStack, template: ItemStack): Boolean =
        ItemStackMatch.isSimilarIgnoringDamageNullZero(candidate, template) ||
            candidate.matchesWithoutData(template, ignoredComponents, true)

    private fun matchesWithEmptyDataRemoved(
        candidate: ItemStack,
        template: ItemStack,
        normalizedTemplate: ItemStack,
    ): Boolean {
        val normalizedCandidate = withoutEmptyCustomData(candidate)
        return (normalizedCandidate !== candidate || normalizedTemplate !== template) &&
            matches(normalizedCandidate, normalizedTemplate)
    }

    private fun withoutEmptyCustomData(item: ItemStack): ItemStack {
        val type = item.dataTypes.firstOrNull { it.key == customDataKey } ?: return item
        val empty = runCatching {
            val root = ItemNbtReader.read(item.serializeAsBytes()) as? Map<*, *>
            val components = root?.get("components") as? Map<*, *>
            (components?.get(customDataKey.toString()) as? Map<*, *>)?.isEmpty() == true
        }.getOrDefault(false)
        return if (empty) item.clone().apply { resetData(type) } else item
    }
}
