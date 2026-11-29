package net.badgersmc.em.application

/**
 * Pure tab-completion helper for `/shop search` (REQ-283). Application layer: stdlib only, no Bukkit —
 * the caller (infrastructure) supplies the item-material names; this just prefix-filters them.
 *
 * Skeleton for TC-1 — filled by `spear:engine` to flip the red test green.
 */
object MaterialSuggestions {

    val searchCategories = SearchCategory.entries.map { category ->
        category.key.split('_').joinToString("_") { it.replaceFirstChar(Char::titlecase) }
    }

    /**
     * Candidates whose name starts with [typed] (case-insensitive), in input order.
     * A blank [typed] returns every candidate.
     */
    fun matching(candidates: List<String>, typed: String): List<String> {
        val allCandidates = when {
            typed.startsWith("category:", ignoreCase = true) -> searchCategories.map { "category:$it" }
            typed.startsWith("item:", ignoreCase = true) -> candidates.map { "item:$it" }
            else -> searchCategories + candidates
        }
        return if (typed.isBlank()) allCandidates
        else allCandidates.filter { it.startsWith(typed, ignoreCase = true) }
    }
}
