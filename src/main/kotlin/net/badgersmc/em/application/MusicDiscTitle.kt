package net.badgersmc.em.application

import io.papermc.paper.datacomponent.DataComponentTypes.JUKEBOX_PLAYABLE
import org.bukkit.inventory.ItemStack
import java.util.Locale

internal object MusicDiscTitle {
    private const val MATERIAL_PREFIX = "MUSIC_DISC_"
    private val titleSeparators = Regex("""[\s_()–—-]+""")
    private val keyPattern = Regex("[A-Z0-9]+(?:_[A-Z0-9]+)*")

    // Resource-pack records share vanilla materials. Trust the playable song, never an anvil name.
    fun customTitle(item: ItemStack): String? {
        if (!isDisc(item.type.name)) return null
        val key = item.getData(JUKEBOX_PLAYABLE)?.jukeboxSong()?.key ?: return null
        if (key.namespace != "enthusia") return null
        return key.key.split('_').joinToString(" ") { it.replaceFirstChar(Char::uppercaseChar) }
    }

    fun materialName(term: String): String? {
        val title = term.uppercase(Locale.ROOT).replace(titleSeparators, "_").trim('_')
            .removePrefix(MATERIAL_PREFIX)
        if (!keyPattern.matches(title)) return null
        return MATERIAL_PREFIX + if (title == "CREATOR_BOX") "CREATOR_MUSIC_BOX" else title
    }

    fun isDisc(materialName: String): Boolean = materialName.startsWith(MATERIAL_PREFIX)

    fun signLabel(materialName: String): ShopSignRenderer.CompactItemLabel? {
        if (!isDisc(materialName)) return null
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
