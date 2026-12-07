package net.badgersmc.em.application

import java.util.Locale

/** Search completions use a registry snapshot provided by the command adapter. */
class MarketSearchSuggestions(
    private val materials: List<String>,
    enchantments: List<EnchantmentOption>,
) {
    data class EnchantmentOption(val namespace: String, val key: String, val maxLevel: Int)

    private val options = enchantments.sortedBy { "${it.namespace}:${it.key}" }

    fun matching(typed: String): List<String> {
        val materialsAndCategories = MaterialSuggestions.matching(materials, typed)
        val explicit = typed.startsWith(ENCHANT_SELECTOR, ignoreCase = true)
        if (!explicit && ':' in typed) return materialsAndCategories
        val term = if (explicit) typed.substring(ENCHANT_SELECTOR.length) else typed
        val namespaced = explicit && ':' in term
        val keyed = namespaced || '_' in term
        val enchantments = options.flatMap { option ->
            val name = suggestionName(option, explicit, namespaced, keyed) ?: return@flatMap emptyList()
            complete(name, option.maxLevel, term)
        }
        val prefix = if (explicit) ENCHANT_SELECTOR else ""
        return (materialsAndCategories + enchantments.map { prefix + it }).distinct()
    }

    private fun suggestionName(option: EnchantmentOption, explicit: Boolean, namespaced: Boolean, keyed: Boolean): String? {
        if (option.namespace != "minecraft" && !explicit) return null
        if (option.namespace != "minecraft" || namespaced) return "${option.namespace}:${option.key}"
        return if (keyed) option.key else displayName(option.key)
    }

    private fun complete(name: String, maxLevel: Int, term: String): List<String> {
        if (name.startsWith(term, ignoreCase = true)) return listOf(name)
        if (!term.startsWith("$name ", ignoreCase = true)) return emptyList()
        val partial = term.substring(name.length + 1).trimStart()
        return (1..maxLevel).map { level ->
            if (partial.firstOrNull()?.isDigit() == true) level.toString() else roman(level)
        }.filter { it.startsWith(partial, ignoreCase = true) }.map { "$name $it" }
    }

    private fun displayName(key: String): String {
        val label = MarketSearchQuery.ENCHANTMENT_NAME_ALIASES.entries.firstOrNull { it.value == key }?.key ?: key
        return label.split('_').joinToString(" ") { word ->
            if (word in LOWERCASE_WORDS) word else word.replaceFirstChar { it.titlecase(Locale.ROOT) }
        }
    }

    private fun roman(level: Int): String = buildString {
        var remaining = level
        for ((value, symbol) in ROMAN_LEVELS) {
            repeat(remaining / value) { append(symbol) }
            remaining %= value
        }
    }

    private companion object {
        const val ENCHANT_SELECTOR = "enchant:"
        val LOWERCASE_WORDS = setOf("of", "the")
        // Registry enchantments have at most 255 levels, so hundreds cover the full range.
        val ROMAN_LEVELS = listOf(100 to "C", 90 to "XC", 50 to "L", 40 to "XL",
            10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I")
    }
}
