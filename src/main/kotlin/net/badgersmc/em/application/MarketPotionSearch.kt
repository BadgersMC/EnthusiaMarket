package net.badgersmc.em.application

import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.PotionMeta
import java.util.Locale

data class MarketPotionSearch internal constructor(
    val name: String,
    val level: Int?,
    val form: Material?,
    val extendedOnly: Boolean,
) {
    internal fun matches(item: ItemStack): Boolean {
        if (item.type !in forms.values || (form != null && item.type != form)) return false
        val meta = item.itemMeta as? PotionMeta ?: return false
        val base = meta.basePotionType?.name?.lowercase(Locale.ROOT) ?: "water"
        val isExtended = base.startsWith("long_")
        if (extendedOnly && !isExtended) return false

        val baseName = base.removePrefix("long_").removePrefix("strong_")
        val baseLevel = if (base.startsWith("strong_")) 2 else 1
        if (canonical(baseName) == name && (level == null || level == baseLevel)) return true

        return (meta.customEffects + meta.basePotionType?.potionEffects.orEmpty()).any { effect ->
            canonical(effect.type.key.key) == name && (level == null || level == effect.amplifier + 1)
        }
    }

    companion object {
        private val forms = mapOf("drinkable" to Material.POTION, "splash" to Material.SPLASH_POTION,
            "lingering" to Material.LINGERING_POTION)
        private val aliases = mapOf("swiftness" to "speed", "leaping" to "jump_boost",
            "healing" to "instant_health", "harming" to "instant_damage")
        private val separator = Regex("""[\s_]+""")
        private val levelSuffix = Regex(" ([+-]?[0-9]+|[ivxlcdm]+)$", RegexOption.IGNORE_CASE)
        private val potionName = Regex("[a-z][a-z0-9_]*")
        private val extendedPrefixes = listOf("long ", "extended ")

        internal fun canonical(name: String): String = aliases[name] ?: name

        internal fun parse(input: String): MarketPotionSearch? {
            var term = input.trim().lowercase(Locale.ROOT).replace(separator, " ")
            val form = forms[term.substringBefore(' ')]
            if (form != null) term = term.substringAfter(' ', "")
            term = term.removePrefix("potion of ")
            val extendedPrefix = extendedPrefixes.any(term::startsWith)
            val extendedSuffix = term.endsWith(" long")
            if (extendedPrefix) term = term.substringAfter(' ')
            return parseEffect(term.removeSuffix(" long"), form, extendedPrefix || extendedSuffix)
        }

        private fun parseEffect(term: String, form: Material?, extendedOnly: Boolean): MarketPotionSearch? {
            val suffix = levelSuffix.find(term)
            val level = suffix?.let { MarketSearchQuery.parseLevel(it.groupValues[1]) ?: return null }
            val name = term.substring(0, suffix?.range?.first ?: term.length).replace(' ', '_')
            if (!potionName.matches(name)) return null
            return MarketPotionSearch(canonical(name), level, form, extendedOnly)
        }
    }
}
