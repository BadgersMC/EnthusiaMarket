package net.badgersmc.em.application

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
        return if (keyed) option.key else EnchantmentText.name(option.key)
    }

    private fun complete(name: String, maxLevel: Int, term: String): List<String> {
        if (name.startsWith(term, ignoreCase = true)) return listOf(name)
        if (!term.startsWith("$name ", ignoreCase = true)) return emptyList()
        val partial = term.substring(name.length + 1).trimStart()
        return (1..maxLevel).map { level ->
            if (partial.firstOrNull()?.isDigit() == true) level.toString() else EnchantmentText.level(level)
        }.filter { it.startsWith(partial, ignoreCase = true) }.map { "$name $it" }
    }

    private companion object {
        const val ENCHANT_SELECTOR = "enchant:"
    }
}
