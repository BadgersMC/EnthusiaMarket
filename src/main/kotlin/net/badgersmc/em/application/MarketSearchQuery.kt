package net.badgersmc.em.application

import org.bukkit.NamespacedKey
import java.util.Locale

/** Explicit selectors avoid collisions between category, material and enchantment names. */
data class MarketSearchQuery(
    val term: String,
    val mode: Mode,
    val bookEnchantment: BookEnchantment? = null,
    val potion: MarketPotionSearch? = null,
) {
    enum class Mode { AUTO, ITEM, CATEGORY, ENCHANTMENT, POTION, DISC }

    data class BookEnchantment(val key: NamespacedKey, val level: Int?)

    val category: SearchCategory? = SearchCategory.resolve(term)
    internal val discMaterial = term.takeIf { mode == Mode.AUTO || mode == Mode.DISC }
        ?.let(MusicDiscTitle::materialName)
    val tickerItem: String? get() = when (mode) {
        Mode.ITEM -> term
        Mode.CATEGORY, Mode.ENCHANTMENT, Mode.POTION, Mode.DISC -> null
        Mode.AUTO -> term.takeIf { category == null }
    }

    companion object {
        fun parse(raw: String): MarketSearchQuery? {
            val input = raw.trim()
            val normalized = input.uppercase(Locale.ROOT).replace(' ', '_')
            val prefix = normalized.substringBefore(':', "")
            val mode = MODES[prefix] ?: return null
            val term = normalized.substringAfter(':', normalized).removePrefix("MINECRAFT:")
            return when (mode) {
                Mode.DISC -> MarketSearchQuery(term, mode).takeIf { it.discMaterial != null }
                Mode.POTION -> MarketPotionSearch.parse(input.substringAfter(':'))
                    ?.let { MarketSearchQuery(term, mode, potion = it) }
                Mode.ENCHANTMENT -> parseEnchantment(input.substringAfter(':').trim())
                    ?.let { MarketSearchQuery(term, mode, it) }
                else -> parseGeneral(term, input, mode)
            }
        }

        private fun parseGeneral(term: String, input: String, mode: Mode): MarketSearchQuery? {
            if (':' in term) return null
            if (term.length < MIN_LENGTH && !isNumberedDisc(term, mode)) return null
            val enchantment = if (mode == Mode.AUTO) parseEnchantment(input) else null
            val potion = if (mode == Mode.AUTO) MarketPotionSearch.parse(input) else null
            val query = MarketSearchQuery(term, mode, enchantment, potion)
            return query.takeUnless { mode == Mode.CATEGORY && it.category == null }
        }

        private fun isNumberedDisc(term: String, mode: Mode) = mode == Mode.AUTO && term == "5"

        private fun parseEnchantment(input: String): BookEnchantment? {
            val levelSuffix = LEVEL_SUFFIX.find(input)
            val name = input.substring(0, levelSuffix?.range?.first ?: input.length)
            val normalizedName = name.lowercase(Locale.ROOT).replace(WHITESPACE, "_")
            val key = NamespacedKey.fromString(ENCHANTMENT_NAME_ALIASES[normalizedName] ?: normalizedName) ?: return null
            val level = levelSuffix?.let { parseLevel(it.groupValues[1]) ?: return null }
            return BookEnchantment(key, level)
        }

        internal fun parseLevel(text: String): Int? {
            val roman = text.uppercase(Locale.ROOT)
            if (!ROMAN_NUMBER.matches(roman)) return text.toIntOrNull()?.takeIf { it > 0 }

            var total = 0
            var previous = 0
            for (letter in roman.reversed()) {
                val value = ROMAN_VALUES.getValue(letter)
                total += if (value < previous) -value else value
                previous = value
            }
            return total
        }

        private const val MIN_LENGTH = 2
        private val MODES = mapOf("" to Mode.AUTO, "ITEM" to Mode.ITEM,
            "CATEGORY" to Mode.CATEGORY, "MINECRAFT" to Mode.ITEM, "ENCHANT" to Mode.ENCHANTMENT, "POTION" to Mode.POTION, "DISC" to Mode.DISC)
        private val WHITESPACE = Regex("\\s+")
        private val LEVEL_SUFFIX = Regex("\\s+([+-]?[0-9]+|[IVXLCDM]+)$", RegexOption.IGNORE_CASE)
        private val ROMAN_NUMBER = Regex("M{0,3}(CM|CD|D?C{0,3})(XC|XL|L?X{0,3})(IX|IV|V?I{0,3})")
        internal val ENCHANTMENT_NAME_ALIASES = mapOf(
            "curse_of_binding" to "binding_curse",
            "curse_of_vanishing" to "vanishing_curse",
        )
        private val ROMAN_VALUES = mapOf('I' to 1, 'V' to 5, 'X' to 10, 'L' to 50, 'C' to 100, 'D' to 500, 'M' to 1000)
    }
}
