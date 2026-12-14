package net.badgersmc.em.application

import io.papermc.paper.datacomponent.DataComponentTypes.CONTAINER
import io.papermc.paper.datacomponent.DataComponentTypes.DAMAGE
import io.papermc.paper.datacomponent.DataComponentTypes.POTION_CONTENTS
import io.papermc.paper.datacomponent.item.PotionContents
import org.bukkit.Material
import org.bukkit.inventory.ItemStack

/** Outgoing stock equivalence for loose potions and boxes containing only potions. */
internal object PotionShulkerStock {
    internal data class Contents(val shell: ItemStack, val potions: Map<ItemStack, Long>)

    fun isShulker(stack: ItemStack): Boolean = stack.type?.name?.endsWith("SHULKER_BOX") == true

    fun isPotion(stack: ItemStack): Boolean = stack.type in potionMaterials

    // Keep brew, effects, custom colour, name and non-empty tags intact on loose bottles.
    fun looseMatcher(template: ItemStack): (ItemStack) -> Boolean {
        fun unit(item: ItemStack) = comparisonUnit(item.clone().apply { amount = 1 })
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
            val unit = item.clone().apply { amount = 1 }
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
