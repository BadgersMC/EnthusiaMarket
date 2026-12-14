package net.badgersmc.em.interaction

import net.badgersmc.em.application.EnchantmentText
import net.badgersmc.em.application.MarketPotionSearch
import net.badgersmc.em.application.MusicDiscTitle
import net.badgersmc.em.application.ShopSignRenderer
import net.badgersmc.em.domain.shop.SignDirection
import net.kyori.adventure.text.Component
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.EnchantmentStorageMeta
import org.bukkit.inventory.meta.PotionMeta

internal fun ShopSignRenderer.linesForItem(
    direction: SignDirection,
    item: ItemStack?,
    amount: Int,
    cost: String,
    fallback: String = "?",
    headerOverride: Component? = null,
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
    val displayName = meta?.displayName()
    val potionLabel = (meta as? PotionMeta)?.takeIf { displayName == null }?.let(::potionSignLabel)
    val material = item?.type?.name
    val compactLabel = label ?: potionLabel
        ?: item?.let(MusicDiscTitle::customTitle)?.let {
            ShopSignRenderer.CompactItemLabel(it, "", moveQuantityToFit = true)
        }
        ?: material?.let(MusicDiscTitle::signLabel)
    return lines(direction, material?.lowercase() ?: fallback, amount, cost, displayName, compactLabel, headerOverride)
}

private fun potionSignLabel(meta: PotionMeta): ShopSignRenderer.CompactItemLabel {
    val base = meta.basePotionType?.name?.lowercase(java.util.Locale.ROOT) ?: "water"
    val custom = meta.customEffects
    val primary = custom.firstOrNull()?.takeIf { base in setOf("water", "awkward", "mundane", "thick") }
    val key = primary?.type?.key?.key ?: base.removePrefix("long_").removePrefix("strong_")
    val level = primary?.let { it.amplifier + 1 } ?: if (base.startsWith("strong_")) 2 else 1
    val suffix = buildString {
        if (level > 1) append(' ').append(EnchantmentText.level(level))
        val extraEffects = custom.size - if (primary != null) 1 else 0
        if (extraEffects > 0) append(" +").append(extraEffects)
    }
    return ShopSignRenderer.CompactItemLabel(
        EnchantmentText.name(MarketPotionSearch.canonical(key)),
        suffix,
        headerDetail = if (base.startsWith("long_")) "Long" else "",
        moveQuantityToFit = true,
    )
}
