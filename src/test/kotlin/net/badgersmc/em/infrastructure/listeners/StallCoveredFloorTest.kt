package net.badgersmc.em.infrastructure.listeners

import com.sk89q.worldedit.math.BlockVector3
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion
import io.mockk.every
import io.mockk.mockk
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.Block
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StallCoveredFloorTest {
    @Test
    fun `covered corners are valid in floor only drafts`() {
        val marketWorld = mockk<World> { every { name } returns "market" }
        val cover = mockk<Block> { every { isPassable } returns false }
        val floor = mockk<Block> {
            every { world } returns marketWorld
            every { type } returns Material.OAK_PLANKS
            every { getRelative(0, 1, 0) } returns cover
        }
        val layer = StallRegionLayer()
        val draft = StallRegionDraft("market", "stall4", floorOnly = true)

        assertNull(StallRegionDraftValidation.pointError(draft, layer, floor))
        assertEquals("stall_region.floor_only", StallRegionDraftValidation.pointError(draft.copy(floorOnly = false), layer, floor))
        every { floor.type } returns Material.AIR
        assertEquals("stall_region.floor_solid_only", StallRegionDraftValidation.pointError(draft, layer, floor))
    }

    @Test
    fun `floor remains bounded by the saved interior even when it is furnished`() {
        val corner = BlockVector3.at(7, 95, 10)
        val inside = ProtectedCuboidRegion("stall4__air_0000", corner.add(0, 1, 0), corner.add(1, 3, 1))
        val previous = ProtectedCuboidRegion("stall4__floor_0000", corner, corner)

        assertTrue(isEditableFloorTile(corner, listOf(inside), emptyList()) { true })
        assertFalse(isEditableFloorTile(corner, listOf(inside), emptyList()) { false })
        assertTrue(isEditableFloorTile(corner, listOf(inside), listOf(previous)) { false })
        assertFalse(isEditableFloorTile(corner.add(0, -1, 0), listOf(inside), emptyList()) { true })
        assertFalse(isEditableFloorTile(corner.add(0, 1, 0), listOf(inside), emptyList()) { true })
        assertFalse(isEditableFloorTile(corner.add(2, 0, 0), listOf(inside), emptyList()) { true })
    }
}
