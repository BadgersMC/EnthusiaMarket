package net.badgersmc.em.interaction

import net.badgersmc.em.application.EnchantmentText
import net.badgersmc.em.application.MusicDiscTitle
import net.badgersmc.em.application.ShopSignRenderer
import net.badgersmc.em.domain.shop.SignDirection
import net.kyori.adventure.text.Component
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.EnchantmentStorageMeta
import org.bukkit.inventory.meta.PotionMeta
import org.bukkit.potion.PotionEffect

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
            ShopSignRenderer.CompactItemLabel(EnchantmentText.name(enchantment.key.key), suffix)
        }
    }
    val potionLabel = (meta as? PotionMeta)?.let(::potionSignLabel)
    val material = item?.type?.name
    val compactLabel = label ?: potionLabel ?: material?.let(MusicDiscTitle::signLabel)
    return lines(direction, material?.lowercase() ?: fallback, amount, cost, meta?.displayName(), compactLabel)
}

private fun potionSignLabel(meta: PotionMeta): ShopSignRenderer.CompactItemLabel {
    val base = meta.basePotionType?.name?.lowercase(java.util.Locale.ROOT) ?: "water"
    val custom = meta.customEffects
    val primary = custom.firstOrNull()?.takeIf { base in setOf("water", "awkward", "mundane", "thick") }
    val key = primary?.type?.key?.key ?: base.removePrefix("long_").removePrefix("strong_")
    val level = potionLevel(base, primary)
    val extraEffects = custom.size - if (primary != null) 1 else 0
    val suffix = potionSuffix(level, base.startsWith("long_"), extraEffects)
    return ShopSignRenderer.CompactItemLabel(EnchantmentText.name(key), suffix)
}

private fun potionLevel(base: String, primary: PotionEffect?): Int =
    primary?.let { it.amplifier + 1 } ?: if (base.startsWith("strong_")) 2 else 1

private fun potionSuffix(level: Int, extended: Boolean, extraEffects: Int): String = buildString {
    if (level > 1) append(' ').append(EnchantmentText.level(level))
    if (extended) append(" Long")
    if (extraEffects > 0) append(" +").append(extraEffects)
}
