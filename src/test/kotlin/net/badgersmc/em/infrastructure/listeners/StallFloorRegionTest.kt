package net.badgersmc.em.infrastructure.listeners

import com.sk89q.worldedit.math.BlockVector3
import com.sk89q.worldguard.protection.flags.Flags
import com.sk89q.worldguard.protection.flags.RegionGroup
import com.sk89q.worldguard.protection.flags.StateFlag
import com.sk89q.worldguard.protection.managers.RegionManager
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import net.badgersmc.em.infrastructure.worldguard.StallRegionComponentId
import java.io.IOException
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StallFloorRegionTest {
    private val market = region("market", 45, 60)
    private val root = region("stall4", 51, 51).apply { priority = 20 }
    private val air = region("stall4__air_0000", 51, 57)
    private val box = StallRegionBox(0, 50, 0, 2, 50, 2)

    @Test
    fun `floor region inherits roster within a single layer without changing the root`() {
        val owner = UUID.randomUUID()
        root.owners.addPlayer(owner)
        val floor = createFloorRegion(root, market, 0, box)

        assertEquals("stall4__floor_0000", floor.id)
        assertEquals("stall4", StallRegionComponentId.root(floor.id))
        assertEquals(20, root.priority)
        assertEquals(21, floor.priority)
        assertEquals(StateFlag.State.ALLOW, floor.getFlag(Flags.BLOCK_BREAK))
        assertEquals(RegionGroup.MEMBERS, floor.getFlag(Flags.BLOCK_BREAK.regionGroupFlag))
        assertEquals(RegionGroup.MEMBERS, floor.getFlag(Flags.BLOCK_PLACE.regionGroupFlag))
        assertEquals(StateFlag.State.ALLOW, floor.getFlag(Flags.INTERACT))
        assertEquals(RegionGroup.MEMBERS, floor.getFlag(Flags.INTERACT.regionGroupFlag))
        assertEquals(StateFlag.State.ALLOW, floor.getFlag(Flags.USE_ANVIL))
        assertEquals(RegionGroup.MEMBERS, floor.getFlag(Flags.USE_ANVIL.regionGroupFlag))
        assertTrue(floor.contains(BlockVector3.at(1, 50, 1)))
        assertFalse(floor.contains(BlockVector3.at(1, 49, 1)))
        assertFalse(floor.contains(BlockVector3.at(1, 51, 1)))
        assertTrue(floor.owners.contains(owner))
        floor.owners.removeAll()
        assertTrue(root.owners.contains(owner))
    }

    @Test
    fun `failed save restores only the old floor and leaves installed interior regions alone`() {
        val old = createFloorRegion(root, market, 0, box)
        val replacement = createFloorRegion(root, market, 0, box.copy(maxX = 1))
        val manager = mockk<RegionManager>(relaxed = true)
        every { manager.save() } throws IOException("first save failed") andThen Unit

        assertFalse(replaceFloorRegions(manager, listOf(old), listOf(replacement)))

        verify { manager.addRegion(replacement) }
        verify { manager.addRegion(old) }
        verify(exactly = 0) { manager.removeRegion(root.id) }
        verify(exactly = 0) { manager.removeRegion(air.id) }
        verify(exactly = 0) { manager.addRegion(root) }
        verify(exactly = 0) { manager.addRegion(air) }
    }

    @Test
    fun `other stall floors are included in overlap checks while legacy interiors stay visible`() {
        val other = region("stall5", 48, 56)
        val floor = region("stall5__floor_0000", 47, 47)
        assertTrue(StallRegionOverlap.overlaps("stall4", "stall", "market", listOf(box), listOf(other, floor)))
        assertTrue(StallRegionOverlap.overlaps(
            "stall4", "stall", "market", listOf(box.copy(minY = 47, maxY = 47)), listOf(other, floor),
        ))
    }

    private fun region(id: String, minY: Int, maxY: Int): ProtectedCuboidRegion =
        ProtectedCuboidRegion(id, BlockVector3.at(0, minY, 0), BlockVector3.at(2, maxY, 2))
}