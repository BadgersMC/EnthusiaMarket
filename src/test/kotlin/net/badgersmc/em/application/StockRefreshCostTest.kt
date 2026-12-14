package net.badgersmc.em.application

import io.mockk.*
import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertEquals

class StockRefreshCostTest {
    @Test fun unrelatedMaterialsSkipMetadataReads() {
        val candidate = mockk<ItemStack> {
            every { type } returns Material.DIRT
            every { isSimilar(any()) } returns false
        }
        val template = mockk<ItemStack> { every { type } returns Material.STONE }
        assertFalse(ItemStackMatch.isSimilarIgnoringDamageNullZero(candidate, template))
        verify(exactly = 0) { candidate.itemMeta; template.itemMeta }
    }

    @Test fun stockBudgetSpreadsFiftyShopsAcrossFourTicks() {
        val sizes = (0..3).map { stockBatchSize(it) }
        assertEquals(50, sizes.sum())
        assertEquals(13, sizes.max())
    }
}
