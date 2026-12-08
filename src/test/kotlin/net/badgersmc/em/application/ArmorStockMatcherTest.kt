package net.badgersmc.em.application

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.papermc.paper.datacomponent.DataComponentTypes.REPAIR_COST
import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ArmorStockMatcherTest {
    @BeforeEach fun start() { MockBukkit.mock() }
    @AfterEach fun stop() { MockBukkit.unmock() }

    @Test fun `armor matcher asks Paper to ignore only prior anvil work`() {
        val template = item(Material.DIAMOND_CHESTPLATE)
        val pristine = item(Material.DIAMOND_CHESTPLATE)
        val damaged = item(Material.DIAMOND_CHESTPLATE)
        every { pristine.matchesWithoutData(template, setOf(REPAIR_COST), true) } returns true
        every { damaged.matchesWithoutData(template, setOf(REPAIR_COST), true) } returns false

        val matches = ItemStackMatch.stockMatcher(template)
        assertTrue(matches(pristine))
        assertFalse(matches(damaged))
        verify(exactly = 1) { damaged.matchesWithoutData(template, setOf(REPAIR_COST), true) }
    }

    @Test fun `ordinary gear keeps its original matcher`() {
        val template = item(Material.DIAMOND_SWORD)
        val candidate = item(Material.DIAMOND_SWORD)
        assertFalse(ItemStackMatch.stockMatcher(template)(candidate))
        verify(exactly = 0) { candidate.matchesWithoutData(any(), any(), any()) }
    }

    private fun item(material: Material): ItemStack = mockk {
        every { type } returns material
        every { isSimilar(any()) } returns false
        every { itemMeta } returns null
    }
}
