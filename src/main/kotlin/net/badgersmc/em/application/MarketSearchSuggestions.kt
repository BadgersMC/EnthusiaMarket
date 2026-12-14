package net.badgersmc.em.application

/** Search completions use a registry snapshot provided by the command adapter. */
class MarketSearchSuggestions(
    private val materials: List<String>,
    enchantments: List<EnchantmentOption>,
    potionTypes: List<String> = emptyList(),
) {
    data class EnchantmentOption(val namespace: String, val key: String, val maxLevel: Int)

    private val options = enchantments.sortedBy { "${it.namespace}:${it.key}" }

    private val potionNames = potionTypes.flatMap { type ->
        val base = type.removePrefix("long_").removePrefix("strong_")
        val suffix = when {
            type.startsWith("long_") -> " Long"
            type.startsWith("strong_") -> " II"
            else -> ""
        }
        listOf(base, MarketPotionSearch.canonical(base)).map { EnchantmentText.name(it) + suffix }
    }.distinct().sorted()

    private val discTitles = materials.mapNotNull { material ->
        MusicDiscTitle.signLabel(material)?.let { it.name + it.suffix }
    }.plus(MusicDiscTitle.rewardTitles).distinct().sorted()

    fun matching(typed: String): List<String> {
        val materialsAndCategories = MaterialSuggestions.matching(materials, typed)
        val itemNames = namedItemSuggestions(typed)
        val explicit = typed.startsWith(ENCHANT_SELECTOR, ignoreCase = true)
        if (!explicit && ':' in typed) return (materialsAndCategories + itemNames).distinct()
        val term = if (explicit) typed.substring(ENCHANT_SELECTOR.length) else typed
        val namespaced = explicit && ':' in term
        val keyed = namespaced || '_' in term
        val enchantments = options.flatMap { option ->
            val name = suggestionName(option, explicit, namespaced, keyed) ?: return@flatMap emptyList()
            complete(name, option.maxLevel, term)
        }
        val prefix = if (explicit) ENCHANT_SELECTOR else ""
        return (materialsAndCategories + enchantments.map { prefix + it } + itemNames).distinct()
    }

    private fun namedItemSuggestions(typed: String): List<String> {
        if (typed.isBlank()) return emptyList()
        return when (typed.substringBefore(':', "").lowercase(java.util.Locale.ROOT)) {
            "potion" -> potionNames.map { "potion:$it" }
            "disc" -> discTitles.map { "disc:$it" }
            "" -> potionNames + discTitles
            else -> emptyList()
        }.filter { it.startsWith(typed, ignoreCase = true) }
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
