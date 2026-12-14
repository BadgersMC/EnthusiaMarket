package net.badgersmc.em.infrastructure.listeners

import io.mockk.*
import net.badgersmc.em.application.StallAccessSettingsService
import net.badgersmc.em.domain.stall.Stall
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Player
import org.bukkit.event.entity.CreatureSpawnEvent
import org.bukkit.event.entity.EntityPlaceEvent
import java.util.UUID
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class StallStandPlacementTest {
    private val actor = UUID.randomUUID()
    private val who = mockk<Player> {
        every { uniqueId } returns actor
        every { hasPermission(any<String>()) } returns false
    }
    private val target = Location(null, 4.5, 100.0, 4.5)
    private val placed = mockk<ArmorStand> { every { location } returns target }
    private val placement = mockk<EntityPlaceEvent>(relaxUnitFun = true) {
        every { entity } returns placed
        every { player } returns who
    }
    private val regions = mockk<StallAccessRegions>()
    private val policy = mockk<StallAccessSettingsService>()
    private val guard = StallMobBucketGuard(regions, mockk(), policy, "market")
    private var tick = 42

    @BeforeTest fun setup() {
        mockkStatic(Bukkit::class)
        every { Bukkit.getCurrentTick() } answers { tick }
    }

    @AfterTest fun cleanup() {
        guard.close()
        unmockkStatic(Bukkit::class)
    }

    @Test fun `stand is denied before consumption if any overlapping stall denies placement`() {
        val first = mockk<Stall>()
        val second = mockk<Stall>()
        every { regions.at(target) } returns listOf(first, second)
        every { policy.mayPlaceStand(first, actor) } returns true
        every { policy.mayPlaceStand(second, actor) } returns false
        guard.checkStand(placement)
        verify(exactly = 1) { placement.isCancelled = true }
        verify(exactly = 0) { placement.isCancelled = false }
    }

    @Test fun `accepted stand skips the overlay check exactly once and only for its own spawn`() {
        guard.rememberStand(placement)
        checkOverlay(spawn(mockk()), expected = true)
        checkOverlay(spawn(), expected = false)
        checkOverlay(spawn(), expected = true)
    }

    @Test fun `expired nonplayer and nonstandard spawns remain subject to the overlay`() {
        guard.rememberStand(placement)
        tick++
        checkOverlay(spawn(), expected = true)
        guard.rememberStand(placement)
        checkOverlay(spawn(reason = CreatureSpawnEvent.SpawnReason.NATURAL), expected = true)
        every { placement.player } returns null
        guard.rememberStand(placement)
        checkOverlay(spawn(), expected = true)
    }

    private fun spawn(stand: ArmorStand = placed, reason: CreatureSpawnEvent.SpawnReason = CreatureSpawnEvent.SpawnReason.DEFAULT) =
        mockk<CreatureSpawnEvent> {
            every { entity } returns stand
            every { spawnReason } returns reason
            every { location } returns target
        }

    private fun checkOverlay(event: CreatureSpawnEvent, expected: Boolean) {
        // A worldless location lets the ordinary overlay path return before any WorldGuard integration.
        guard.enforceSpawn(event)
        verify(exactly = if (expected) 1 else 0) { event.location }
        verify(exactly = 0) { event.isCancelled = false }
    }
}
