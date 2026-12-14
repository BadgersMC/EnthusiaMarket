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

    @Test fun stallNineSpeedBarrel() {
        val marker = org.bukkit.NamespacedKey("lumaguilds", "progression_brewed_unclaimed")
        val awarded = org.bukkit.NamespacedKey("lumaguilds", "progression_brewing_xp_awarded")
        val byte = org.bukkit.persistence.PersistentDataType.BYTE
        val plain = ItemStack(Material.SPLASH_POTION)
        plain.editMeta(org.bukkit.inventory.meta.PotionMeta::class.java) {
            it.basePotionType = org.bukkit.potion.PotionType.STRONG_SWIFTNESS
        }
        val tagged = plain.clone().apply { editMeta { it.persistentDataContainer.set(marker, byte, 1) } }
        val barrel = org.bukkit.Bukkit.createInventory(null, 27)
        val bottles = Array(27) { if (it == 26) plain.clone() else tagged.clone() }
        bottles.forEachIndexed { slot, bottle -> barrel.setItem(slot, bottle) }
        assertEquals(27, ItemStackMatch.countStock(barrel, plain))
        assertEquals(27, ItemStackMatch.countStock(barrel, tagged))
        assertEquals(26, bottles.count { it.itemMeta!!.persistentDataContainer.has(marker) })
        assertFalse(plain.isSimilar(tagged))
        val matches = ItemStackMatch.stockMatcher(plain)
        val (collected, missing) = removeAndCollectSimilar(barrel, plain, 27, matches)
        assertTrue(missing.isEmpty())
        assertEquals(27, collected.sumOf { it.amount })
        assertEquals(26, collected.count { it.itemMeta!!.persistentDataContainer.has(marker) })
        assertEquals(0, ItemStackMatch.countStock(barrel, plain))
        assertTrue(matches(plain.clone().apply { editMeta { it.persistentDataContainer.set(awarded, byte, 1) } }))
        assertFalse(matches(tagged.clone().apply {
            editMeta { it.persistentDataContainer.set(org.bukkit.NamespacedKey("other", "unique"), byte, 1) }
        }))
        assertFalse(matches(tagged.clone().apply {
            editMeta(org.bukkit.inventory.meta.PotionMeta::class.java) { it.basePotionType = org.bukkit.potion.PotionType.LONG_SWIFTNESS }
        }))
    }

    private fun stack(material: Material, copy: ItemStack): ItemStack {
        every { copy.itemMeta } returns null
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
