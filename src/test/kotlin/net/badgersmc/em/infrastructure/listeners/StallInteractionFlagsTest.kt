package net.badgersmc.em.infrastructure.listeners

import com.sk89q.worldedit.math.BlockVector3
import com.sk89q.worldguard.protection.flags.Flags
import com.sk89q.worldguard.protection.flags.RegionGroup
import com.sk89q.worldguard.protection.flags.StateFlag
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion
import net.badgersmc.em.infrastructure.worldguard.WorldGuardRegionMemberSync
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StallInteractionFlagsTest {
    @Test
    fun `ownership resync repairs existing regions without changing explicit overrides or the marker`() {
        val root = region("stall4")
        val interior = region("stall4__air_0000")
        val floor = region("stall4__floor_0000").apply {
            setFlag(Flags.USE_ANVIL, StateFlag.State.DENY)
            setFlag(Flags.CHEST_ACCESS, StateFlag.State.DENY)
        }
        val floorWithoutFlags = region("stall4__floor_0001")
        val sync = object : WorldGuardRegionMemberSync() {
            override fun findRegions(world: String, regionId: String) = listOf(root, interior, floor, floorWithoutFlags)
        }

        sync.setOwner("world", "stall4", UUID.randomUUID())

        assertNull(root.getFlag(Flags.USE_ANVIL))
        assertNull(root.getFlag(Flags.CHEST_ACCESS))
        assertNull(interior.getFlag(Flags.CHEST_ACCESS))
        assertEquals(StateFlag.State.ALLOW, interior.getFlag(Flags.USE_ANVIL))
        assertEquals(RegionGroup.ALL, interior.getFlag(Flags.USE_ANVIL.regionGroupFlag))
        assertEquals(StateFlag.State.DENY, floor.getFlag(Flags.USE_ANVIL))
        assertEquals(StateFlag.State.DENY, floor.getFlag(Flags.CHEST_ACCESS))
        assertEquals(StateFlag.State.ALLOW, floor.getFlag(Flags.INTERACT))
        assertEquals(RegionGroup.MEMBERS, floor.getFlag(Flags.INTERACT.regionGroupFlag))
        assertEquals(StateFlag.State.ALLOW, floorWithoutFlags.getFlag(Flags.USE_ANVIL))
        assertEquals(RegionGroup.MEMBERS, floorWithoutFlags.getFlag(Flags.USE_ANVIL.regionGroupFlag))
        assertEquals(StateFlag.State.ALLOW, floorWithoutFlags.getFlag(Flags.CHEST_ACCESS))
        assertEquals(RegionGroup.MEMBERS, floorWithoutFlags.getFlag(Flags.CHEST_ACCESS.regionGroupFlag))
        assertNull(floorWithoutFlags.getFlag(Flags.BLOCK_BREAK))
    }

    private fun region(id: String) =
        ProtectedCuboidRegion(id, BlockVector3.at(0, 0, 0), BlockVector3.at(0, 0, 0))
}
