package net.badgersmc.em.infrastructure.listeners

import org.bukkit.Material
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerBucketEmptyEvent
import org.bukkit.plugin.Plugin
import io.mockk.*
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class SnowResyncTest {
    @Test fun `denied bucket resends current block next tick only to a nearby connected viewer`() {
        val task = slot<Runnable>()
        val plugin = mockk<Plugin>()
        every { plugin.server.scheduler.runTask(plugin, capture(task)) } returns mockk()
        every { plugin.server.pluginManager.isPluginEnabled("packetevents") } returns false
        val level = mockk<World>()
        every { level.isChunkLoaded(0, 0) } returns true
        val pos = Location(level, 1.0, 65.0, 1.0)
        val target = mockk<Block> {
            every { world } returns level
            every { x } returns 1
            every { z } returns 1
            every { location } returns pos
            every { blockData } returns mockk()
        }
        val viewer = mockk<Player> {
            every { isOnline } returns true
            every { location } returns pos
        }
        val data = target.blockData
        justRun { viewer.sendBlockChange(pos, data) }
        val event = mockk<PlayerBucketEmptyEvent> {
            every { player } returns viewer
            every { block } returns target
            every { bucket } returns Material.POWDER_SNOW_BUCKET
            every { isCancelled } returns true
        }
        val listener = SnowResync(plugin)
        listener.bucket(event)
        verify(exactly = 0) { viewer.sendBlockChange(pos, data) }
        task.captured.run()
        listener.bucket(event)
        every { viewer.isOnline } returns false
        task.captured.run()
        verify(exactly = 1) { viewer.sendBlockChange(pos, data) }
    }

    @Test fun `only denied powder snow is corrected with authoritative freeze ticks`() {
        val queue = SnowCorrections<String, Int>()
        val scheduled = mutableListOf<() -> Unit>()
        val sent = mutableListOf<Pair<Set<Int>, Int>>()
        var ticks = 0
        fun use(denied: Boolean, material: Material, pos: Int) =
            queue.request("viewer", pos, denied, material, { scheduled.add(it) }) {
                sent.add(it to ticks)
            }
        use(false, Material.POWDER_SNOW_BUCKET, 1)
        use(true, Material.WATER_BUCKET, 2)
        assertEquals(0, scheduled.size)
        repeat(100) { use(true, Material.POWDER_SNOW_BUCKET, 3) }
        use(true, Material.POWDER_SNOW_BUCKET, 4)
        ticks = 17
        scheduled.single().invoke()
        assertEquals(listOf(setOf(3, 4) to 17), sent)
        use(true, Material.POWDER_SNOW_BUCKET, 4)
        assertEquals(2, scheduled.size)
    }
}
