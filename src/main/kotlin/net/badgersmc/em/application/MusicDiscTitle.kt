package net.badgersmc.em.application

import java.util.Locale

internal object MusicDiscTitle {
    private const val MATERIAL_PREFIX = "MUSIC_DISC_"
    private val titleSeparators = Regex("""[\s_()]+""")
    private val keyPattern = Regex("[A-Z0-9]+(?:_[A-Z0-9]+)*")

    fun materialName(term: String): String? {
        val title = term.uppercase(Locale.ROOT).replace(titleSeparators, "_").trim('_')
            .removePrefix(MATERIAL_PREFIX)
        if (!keyPattern.matches(title)) return null
        return MATERIAL_PREFIX + title
    }

    fun signLabel(materialName: String): ShopSignRenderer.CompactItemLabel? {
        if (!materialName.startsWith(MATERIAL_PREFIX)) return null
        val key = materialName.removePrefix(MATERIAL_PREFIX)
        if (key == "CREATOR_MUSIC_BOX") return ShopSignRenderer.CompactItemLabel("Creator", " (Box)")
        val title = when (key) {
            "OTHERSIDE" -> "otherside"
            else -> key.lowercase(Locale.ROOT).split('_').joinToString(" ") {
                it.replaceFirstChar { char -> char.titlecase(Locale.ROOT) }
            }
        }
        return ShopSignRenderer.CompactItemLabel(title, "")
    }
}
