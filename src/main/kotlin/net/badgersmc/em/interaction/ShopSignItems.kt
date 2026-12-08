package net.badgersmc.em.interaction

import net.badgersmc.em.application.EnchantmentText
import net.badgersmc.em.application.ShopSignRenderer
import net.badgersmc.em.domain.shop.SignDirection
import net.kyori.adventure.text.Component
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.EnchantmentStorageMeta

internal fun ShopSignRenderer.linesForItem(
    direction: SignDirection,
    item: ItemStack?,
    amount: Int,
    cost: String,
    fallback: String = "?",
): List<Component> {
    val meta = item?.itemMeta
    val label = (meta as? EnchantmentStorageMeta)?.let { book ->
        val stored = book.storedEnchants
        stored.entries.minByOrNull { it.key.key.toString() }?.let { (enchantment, level) ->
            val suffix = buildString {
                if (level != 1 || enchantment.maxLevel != 1) append(' ').append(EnchantmentText.level(level))
                if (stored.size > 1) append(" +").append(stored.size - 1)
            }
            ShopSignRenderer.EnchantedBookLabel(EnchantmentText.name(enchantment.key.key), suffix)
        }
    }
    return lines(direction, item?.type?.name?.lowercase() ?: fallback, amount, cost, meta?.displayName(), label)
}
