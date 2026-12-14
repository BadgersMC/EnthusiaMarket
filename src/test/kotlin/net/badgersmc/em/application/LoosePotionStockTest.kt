package net.badgersmc.em.application

import io.mockk.*
import io.papermc.paper.datacomponent.DataComponentTypes.DAMAGE
import io.papermc.paper.datacomponent.DataComponentTypes.POTION_CONTENTS
import org.bukkit.Material
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.*

class LoosePotionStockTest {
    @BeforeEach fun start() { MockBukkit.mock() }
    @AfterEach fun stop() { MockBukkit.unmock() }

    @Test fun `barrel counts equivalent loose potions without changing prices or accepting other brews`() {
        for (material in listOf(Material.POTION, Material.SPLASH_POTION, Material.LINGERING_POTION)) {
            val clean = mockk<ItemStack>()
            val listing = stack(material, clean)
            val bottle = stack(material, clean)
            val other = stack(material, mockk())
            val inventory = mockk<Inventory>()
            every { inventory.storageContents } returns Array(27) { bottle }
            assertEquals(27, ItemStackMatch.countStock(inventory, listing))
            assertTrue(ItemStackMatch.hasStockVariants(listing))
            assertFalse(ItemStackMatch.stockMatcher(listing)(other))
            assertFalse(ItemStackMatch.stockMatcher(listing)(stack(Material.GLASS_BOTTLE, clean)))
            assertEquals(0, ItemStackMatch.countSimilar(inventory, listing))
            verify(atLeast = 1) { clean.resetData(DAMAGE) }
            verify(exactly = 0) { bottle.resetData(any()) }
        }
    }

    private fun stack(material: Material, copy: ItemStack): ItemStack {
        every { copy.dataTypes } returns emptySet()
        every { copy.getData(DAMAGE) } returns 0
        every { copy.getData(POTION_CONTENTS) } returns null
        justRun { copy.resetData(DAMAGE) }
        justRun { copy.amount = 1 }
        return mockk {
            every { type } returns material
            every { amount } returns 1
            every { itemMeta } returns null
            every { isSimilar(any()) } returns false
            every { clone() } returns copy
        }
    }
}
