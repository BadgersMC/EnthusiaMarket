package net.badgersmc.em.infrastructure.listeners

import com.sk89q.worldedit.math.BlockVector3
import com.sk89q.worldguard.protection.RegionResultSet
import com.sk89q.worldguard.protection.flags.Flags
import com.sk89q.worldguard.protection.flags.StateFlag.State
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion
import com.sk89q.worldguard.protection.regions.ProtectedRegion
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import net.badgersmc.em.application.StallAccessSettingsService
import net.badgersmc.em.domain.ports.RegionProvider
import net.badgersmc.em.domain.stall.Stall
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.Waterlogged
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerBucketEmptyEvent
import org.bukkit.util.BoundingBox
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class StallMobBucketTargetTest {
    private val adjacent = mockk<Block>()
    private val clicked = mockk<Block>()
    private val event = mockk<PlayerBucketEmptyEvent> {
        every { block } returns adjacent
        every { blockClicked } returns clicked
        every { bucket } returns Material.COD_BUCKET
    }

    @Test
    fun `fluid fallback does not move the spawn off the clicked waterlogged block`() {
        every { clicked.type } returns Material.OAK_SLAB
        every { clicked.blockData } returns mockk<Waterlogged>()
        assertSame(clicked, StallMobBucketGuard.spawnBlock(event))
    }

    @Test
    fun `aquatic plants act as liquid containers without the waterlogged property`() {
        for (plant in listOf(Material.KELP, Material.KELP_PLANT, Material.SEAGRASS, Material.TALL_SEAGRASS)) {
            every { clicked.type } returns plant
            assertSame(clicked, StallMobBucketGuard.spawnBlock(event))
        }
    }

    @Test
    fun `split destination crossing either side of a stall wall is denied before the bucket empties`() {
        val fixture = Boundary()
        every { fixture.footprints.regionAt("world", 4, 100, 0) } returns "stall7"
        every { fixture.footprints.regionAt("world", 5, 100, 0) } returns null
        every { fixture.regions.at(fixture.inside) } returns listOf(fixture.stall)
        every { fixture.regions.at(fixture.outside) } returns emptyList()

        every { adjacent.location } returns fixture.outside
        every { clicked.location } returns fixture.inside
        fixture.guard.checkBucket(event)
        verify(exactly = 1) { event.isCancelled = true }

        every { adjacent.location } returns fixture.inside
        every { clicked.location } returns fixture.outside
        fixture.guard.checkBucket(event)
        verify(exactly = 2) { event.isCancelled = true }
    }

    @Test
    fun `a collision lift above the stall is denied before emptying`() {
        val fixture = Boundary()
        val above = fixture.inside.clone().add(0.0, 1.0, 0.0)
        every { adjacent.location } returns fixture.inside
        every { clicked.location } returns fixture.inside
        every { clicked.collisionShape.boundingBoxes } returns listOf(BoundingBox(0.0, 0.5, 0.0, 1.0, 1.0, 1.0))
        every { clicked.getRelative(BlockFace.UP).location } returns above
        every { fixture.footprints.regionAt("world", 4, 100, 0) } returns "stall7"
        every { fixture.footprints.regionAt("world", 4, 101, 0) } returns null
        every { fixture.regions.at(fixture.inside) } returns listOf(fixture.stall)

        fixture.guard.checkBucket(event)
        verify(exactly = 1) { event.isCancelled = true }
    }

    @Test
    fun `parent denial is lifted for the stall while competing denials retain their priority`() {
        val market = spawnRegion("market", 10, State.DENY)
        val stall = spawnRegion("stall7__air_0000", 21, null).apply { parent = market }
        val overlay = spawnRegion("em_mob_bucket_${stall.id}", 21, State.ALLOW)
        assertFalse(RegionResultSet(mutableListOf(stall, market, overlay), null).testState(null, Flags.MOB_SPAWNING))

        overlay.priority = StallMobBucketGuard.overlayPriority(stall, market.id)
        assertEquals(22, overlay.priority)
        assertTrue(RegionResultSet(mutableListOf(stall, market, overlay), null).testState(null, Flags.MOB_SPAWNING))
        val owned = mapOf(overlay.id to overlay)
        assertTrue(StallMobBucketGuard.preservesPeerSpawnDenials(setOf(stall, market, overlay), owned, null))

        val peer = spawnRegion("aquarium-protection", 21, State.DENY)
        assertFalse(StallMobBucketGuard.preservesPeerSpawnDenials(setOf(stall, market, overlay, peer), owned, null))
        stall.setFlag(Flags.MOB_SPAWNING, State.DENY)
        assertEquals(21, StallMobBucketGuard.overlayPriority(stall, market.id))
        stall.setFlag(Flags.MOB_SPAWNING, null)
        stall.parent = peer
        assertEquals(21, StallMobBucketGuard.overlayPriority(stall, market.id))
    }

    private fun spawnRegion(id: String, priority: Int, spawn: State?): ProtectedRegion =
        ProtectedCuboidRegion(id, BlockVector3.ZERO, BlockVector3.at(4, 4, 4)).apply {
            this.priority = priority
            setFlag(Flags.MOB_SPAWNING, spawn)
        }

    private inner class Boundary {
        private val actor = UUID.randomUUID()
        private val world = mockk<World> { every { name } returns "world" }
        val inside = Location(world, 4.0, 100.0, 0.0)
        val outside = Location(world, 5.0, 100.0, 0.0)
        val stall = mockk<Stall>()
        val regions = mockk<StallAccessRegions>()
        val footprints = mockk<RegionProvider>()
        private val settings = mockk<StallAccessSettingsService>()
        val guard = StallMobBucketGuard(regions, footprints, settings, "market")

        init {
            every { event.player } returns mockk<Player> { every { uniqueId } returns actor }
            every { event.isCancelled = true } returns Unit
            every { clicked.type } returns Material.OAK_SLAB
            every { clicked.blockData } returns mockk<Waterlogged>()
            every { clicked.collisionShape.boundingBoxes } returns emptyList()
            every { settings.mayReleaseMobBucket(stall, actor) } returns true
        }
    }

    @Test
    fun `solid supports and fluidless buckets spawn at the event destination`() {
        every { clicked.type } returns Material.STONE
        every { clicked.blockData } returns mockk<BlockData>()
        assertSame(adjacent, StallMobBucketGuard.spawnBlock(event))
        every { event.bucket } returns Material.SULFUR_CUBE_BUCKET
        every { clicked.type } returns Material.OAK_SLAB
        every { clicked.blockData } returns mockk<Waterlogged>()
        assertSame(adjacent, StallMobBucketGuard.spawnBlock(event))
    }
}
