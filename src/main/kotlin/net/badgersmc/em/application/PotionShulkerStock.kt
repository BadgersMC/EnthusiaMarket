package net.badgersmc.em.application

import io.papermc.paper.datacomponent.DataComponentTypes.CONTAINER
import io.papermc.paper.datacomponent.DataComponentTypes.DAMAGE
import io.papermc.paper.datacomponent.DataComponentTypes.POTION_CONTENTS
import io.papermc.paper.datacomponent.item.PotionContents
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.persistence.PersistentDataType
import org.bukkit.inventory.ItemStack

/** Outgoing stock equivalence for loose potions and boxes containing only potions. */
internal object PotionShulkerStock {
    internal data class Contents(val shell: ItemStack, val potions: Map<ItemStack, Long>)

    fun isShulker(stack: ItemStack): Boolean = stack.type?.name?.endsWith("SHULKER_BOX") == true

    fun isPotion(stack: ItemStack): Boolean = stack.type in potionMaterials

    // LumaGuilds sets these byte flags at brewing and collection. Never change delivered items.
    private val brewingFlags = listOf(
        NamespacedKey("lumaguilds", "progression_brewed_unclaimed"),
        NamespacedKey("lumaguilds", "progression_brewing_xp_awarded"),
    )

    private fun potionUnit(item: ItemStack): ItemStack {
        val copy = item.clone().apply { amount = 1 }
        val meta = copy.itemMeta ?: return copy
        val data = meta.persistentDataContainer
        var changed = false
        for (key in brewingFlags) {
            if (data.has(key, PersistentDataType.BYTE) && data.get(key, PersistentDataType.BYTE) == 1.toByte()) {
                data.remove(key)
                changed = true
            }
        }
        if (changed) copy.itemMeta = meta
        return copy
    }

    fun looseMatcher(template: ItemStack): (ItemStack) -> Boolean {
        fun unit(item: ItemStack) = comparisonUnit(potionUnit(item))
        val expected by lazy(LazyThreadSafetyMode.NONE) { unit(template) }
        return { candidate ->
            candidate.type == template.type && (candidate.isSimilar(template) || expected == unit(candidate))
        }
    }

    fun describe(stack: ItemStack): Contents? {
        val contents = stack.getData(CONTAINER)?.contents()?.filterNot { it.type.isAir } ?: return null
        if (contents.isEmpty() || contents.any { it.type !in potionMaterials }) return null
        val potions = mutableMapOf<ItemStack, Long>()
        for (item in contents) {
            val unit = potionUnit(item)
            val potion = unit.getData(POTION_CONTENTS)
            if (potion?.customColor() != null) {
                val withoutColor = PotionContents.potionContents().addCustomEffects(potion.customEffects())
                potion.potion()?.let(withoutColor::potion)
                potion.customName()?.let(withoutColor::customName)
                unit.setData(POTION_CONTENTS, withoutColor)
            }
            potions.merge(comparisonUnit(unit), item.amount.toLong(), Long::plus)
        }
        val shell = stack.clone().apply { amount = 1; resetData(CONTAINER) }
        return Contents(comparisonUnit(shell), potions)
    }

    /** A saved listing may carry explicit zero damage although neither material wears. */
    private fun comparisonUnit(copy: ItemStack): ItemStack {
        if (copy.getData(DAMAGE) == 0) copy.resetData(DAMAGE)
        return StockCustomData.withoutEmpty(copy)
    }

    private val potionMaterials = setOf(Material.POTION, Material.SPLASH_POTION, Material.LINGERING_POTION)
}
