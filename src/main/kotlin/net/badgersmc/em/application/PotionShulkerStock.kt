package net.badgersmc.em.application

import io.papermc.paper.datacomponent.DataComponentTypes.CONTAINER
import io.papermc.paper.datacomponent.DataComponentTypes.POTION_CONTENTS
import io.papermc.paper.datacomponent.item.PotionContents
import org.bukkit.Material
import org.bukkit.inventory.ItemStack

/** Outgoing stock equivalence for boxes containing only potions. */
internal object PotionShulkerStock {
    internal data class Contents(val shell: ItemStack, val potions: Map<ItemStack, Long>)

    fun isShulker(stack: ItemStack): Boolean = stack.type?.name?.endsWith("SHULKER_BOX") == true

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
            potions.merge(unit, item.amount.toLong(), Long::plus)
        }
        return Contents(stack.clone().apply { amount = 1; resetData(CONTAINER) }, potions)
    }

    private val potionMaterials = setOf(Material.POTION, Material.SPLASH_POTION, Material.LINGERING_POTION)
}
