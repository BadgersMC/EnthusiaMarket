package net.badgersmc.em.application

import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack

/** Drops only an explicitly empty custom-data compound from a comparison copy. */
internal object StockCustomData {
    private val customDataKey = NamespacedKey.minecraft("custom_data")

    fun withoutEmpty(item: ItemStack): ItemStack {
        val type = item.dataTypes.firstOrNull { it.key == customDataKey } ?: return item
        val empty = runCatching {
            val root = ItemNbtReader.read(item.serializeAsBytes()) as? Map<*, *>
            val components = root?.get("components") as? Map<*, *>
            (components?.get(customDataKey.toString()) as? Map<*, *>)?.isEmpty() == true
        }.getOrDefault(false)
        return if (empty) item.clone().apply { resetData(type) } else item
    }
}
