package net.badgersmc.em.application

import java.util.Locale

internal object EnchantmentText {
    fun name(key: String): String {
        val label = MarketSearchQuery.ENCHANTMENT_NAME_ALIASES.entries.firstOrNull { it.value == key }?.key ?: key
        return label.split('_').joinToString(" ") { word ->
            if (word in LOWERCASE_WORDS) word else word.replaceFirstChar { it.titlecase(Locale.ROOT) }
        }
    }

    fun level(level: Int): String = if (level in 1..3999) buildString {
        var remaining = level
        for ((value, symbol) in ROMAN_LEVELS) {
            repeat(remaining / value) { append(symbol) }
            remaining %= value
        }
    } else level.toString()

    private val LOWERCASE_WORDS = setOf("of", "the")
    private val ROMAN_LEVELS = listOf(1000 to "M", 900 to "CM", 500 to "D", 400 to "CD",
        100 to "C", 90 to "XC", 50 to "L", 40 to "XL",
        10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I")
}
