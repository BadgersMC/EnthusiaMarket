package net.badgersmc.em.infrastructure.listeners

import io.mockk.every
import io.mockk.mockk
import io.mockk.unmockkAll
import net.badgersmc.em.application.StallAccessSettingsService
import net.badgersmc.em.domain.stall.*
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.entity.Player
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.mockbukkit.mockbukkit.MockBukkit
import java.time.Instant
import java.util.UUID
import kotlin.test.*

class StallEffectGuardTest {
    @AfterTest fun cleanup() { unmockkAll(); if (MockBukkit.isMocked()) MockBukkit.unmock() }

    @Test fun `existing invisibility is suppressed and only original remaining duration returns on exit`() {
        val server = MockBukkit.mock()
        val player = server.addPlayer()
        val plugin = MockBukkit.createMockPlugin()
        val stall = Stall(StallId("s"), "s", "world", StallState.OWNED, OwnerRef.solo(UUID.randomUUID()),
            Instant.now(), 100, RentTerms.formula(1.0))
        val regions = mockk<StallAccessRegions>()
        val access = mockk<StallAccessSettingsService>()
        val permissions = mockk<StallAccessListener>()
        every { regions.at(any()) } returns listOf(stall)
        every { access.current(stall) } returns StallAccessSettings.defaults(stall)
        every { permissions.allowed(any(), any(), any()) } returns true
        val guard = StallEffectGuard(plugin, regions, access, permissions)
        val now = System.currentTimeMillis()
        player.addPotionEffect(PotionEffect(PotionEffectType.INVISIBILITY, 100, 2, true, false, false))
        player.addPotionEffect(PotionEffect(PotionEffectType.SPEED, 100, 0))
        guard.reconcile(player, now)
        assertNull(player.getPotionEffect(PotionEffectType.INVISIBILITY))
        assertNotNull(player.getPotionEffect(PotionEffectType.SPEED))
        every { regions.at(any()) } returns emptyList()
        guard.reconcile(player, now + 2500)
        val restored = assertNotNull(player.getPotionEffect(PotionEffectType.INVISIBILITY))
        assertEquals(50, restored.duration)
        assertEquals(2, restored.amplifier)
        assertTrue(restored.isAmbient)
        assertFalse(restored.hasParticles())
        guard.close()
    }

    @Test fun `expired invisibility does not become infinite or return after leaving`() {
        val server = MockBukkit.mock()
        val player = server.addPlayer()
        val plugin = MockBukkit.createMockPlugin()
        val stall = Stall(StallId("s"), "s", "world", StallState.OWNED, OwnerRef.solo(UUID.randomUUID()),
            Instant.now(), 100, RentTerms.formula(1.0))
        val regions = mockk<StallAccessRegions>()
        val access = mockk<StallAccessSettingsService>()
        val permissions = mockk<StallAccessListener>()
        every { regions.at(any()) } returns listOf(stall)
        every { access.current(stall) } returns StallAccessSettings.defaults(stall)
        every { permissions.allowed(any(), any(), any()) } returns true
        val guard = StallEffectGuard(plugin, regions, access, permissions)
        player.addPotionEffect(PotionEffect(PotionEffectType.INVISIBILITY, 2, 0))
        val now = System.currentTimeMillis()
        guard.reconcile(player, now)
        every { regions.at(any()) } returns emptyList()
        guard.reconcile(player, now + 150)
        assertNull(player.getPotionEffect(PotionEffectType.INVISIBILITY))
        guard.close()
    }

    @Test fun `newly blacklisted visitor is moved to a nearby safe exit even without a saved location`() {
        MockBukkit.mock()
        val world = mockk<World>()
        val player = mockk<Player>()
        val inside = Location(world, 100.5, 80.0, 100.5, 90f, 10f)
        val exit = Location(world, 103.5, 80.0, 100.5, 90f, 10f)
        val blocks = mutableMapOf(
            Triple(102, 79, 100) to Material.STONE,
            Triple(102, 80, 100) to Material.STONE,
            Triple(103, 79, 100) to Material.STONE,
        )
        fun blockAt(x: Int, y: Int, z: Int): Block = mockk {
            val material = blocks[Triple(x, y, z)] ?: Material.AIR
            every { type } returns material
            every { isPassable } returns material.isAir
            every { isLiquid } returns false
            every { getRelative(0, any(), 0) } answers { blockAt(x, y + secondArg<Int>(), z) }
        }
        every { world.minHeight } returns -64
        every { world.maxHeight } returns 320
        every { world.worldBorder } returns mockk { every { isInside(any()) } returns true }
        every { world.isChunkLoaded(any<Int>(), any<Int>()) } returns true
        every { world.getBlockAt(any<Location>()) } answers {
            val location = firstArg<Location>()
            blockAt(location.blockX, location.blockY, location.blockZ)
        }
        every { world.getBlockAt(any<Int>(), any<Int>(), any<Int>()) } answers {
            blockAt(firstArg(), secondArg(), thirdArg())
        }
        every { world.spawnLocation } returns Location(world, 0.5, 80.0, 0.5)
        var currentLocation = inside
        every { player.world } returns world
        every { player.uniqueId } returns UUID.randomUUID()
        every { player.activePotionEffects } returns emptyList()
        every { player.location } answers { currentLocation }
        every { player.teleport(any<Location>()) } answers {
            currentLocation = firstArg()
            true
        }
        val regions = mockk<StallAccessRegions>()
        every { regions.at(any()) } returns emptyList()
        val permissions = mockk<StallAccessListener>()
        every { permissions.allowed(any(), any(), StallCapability.ENTRY) } answers {
            val location = secondArg<Location>()
            location.blockX >= 102 || location.blockX < 90
        }
        val guard = StallEffectGuard(MockBukkit.createMockPlugin(), regions, mockk(), permissions)
        guard.reconcile(player)
        assertEquals(exit, player.location)

        currentLocation = inside
        blocks.clear()
        every { world.isChunkLoaded(any<Int>(), any<Int>()) } answers { firstArg<Int>() == 0 && secondArg<Int>() == 0 }
        guard.reconcile(player)
        assertEquals(inside, player.location)
        guard.close()
    }
}
