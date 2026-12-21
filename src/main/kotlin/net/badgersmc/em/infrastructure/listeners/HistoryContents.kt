package net.badgersmc.em.infrastructure.listeners

import org.bukkit.Material
import org.bukkit.block.ShulkerBox
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.BlockStateMeta
import org.bukkit.inventory.meta.BundleMeta

/** Read direct contents on the event thread. Never persist player-authored names, lore or NBT. */
internal fun historyContents(item: ItemStack): String? {
    val type = item.type.name
    if (!type.endsWith("SHULKER_BOX") && !type.endsWith("BUNDLE")) return null
    return try {
        val stacks = when (val meta = item.itemMeta) {
            is BundleMeta -> meta.items
            is BlockStateMeta -> (meta.blockState as? ShulkerBox)?.inventory?.contents?.filterNotNull()
            else -> null
        } ?: return null
        val totals = linkedMapOf<Material, Long>()
        for (stack in stacks) {
            if (!stack.type.isAir && stack.amount > 0) {
                totals[stack.type] = totals.getOrDefault(stack.type, 0L) + stack.amount
            }
        }
        if (totals.isEmpty()) return "Empty"
        totals.map { (material, count) ->
            val name = material.name.lowercase().split('_').joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
            "${count}x $name"
        }.joinToString("\n", limit = 64, truncated = "More items")
    } catch (_: RuntimeException) {
        // Unreadable metadata must not discard the sale or its attribution.
        null
    }
}
