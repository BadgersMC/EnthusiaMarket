package net.badgersmc.em.infrastructure.listeners

import io.mockk.every
import io.mockk.mockk
import io.mockk.unmockkAll
import net.badgersmc.em.application.StallAccessSettingsService
import net.badgersmc.em.domain.stall.*
import net.enthusia.staff.paper.api.StaffSessionService
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.plugin.ServicePriority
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

    @Test fun `blacklisted staff remain inside during Staff Mode and safely exit when it ends`() {
        val server = MockBukkit.mock()
        val world = server.addSimpleWorld("market")
        val player = server.addPlayer()
        val inside = Location(world, 100.5, 80.0, 100.5, 90f, 10f)
        val exit = Location(world, 103.5, 80.0, 100.5, 90f, 10f)
        world.getChunkAt(inside).load()
        world.getChunkAt(world.spawnLocation).load()
        assertTrue(world.isChunkLoaded(exit.blockX shr 4, exit.blockZ shr 4))
        world.getBlockAt(102, 79, 100).type = Material.STONE
        world.getBlockAt(102, 80, 100).type = Material.STONE
        world.getBlockAt(103, 79, 100).type = Material.STONE
        player.teleport(inside)
        val stall = Stall(StallId("s"), "s", "market", StallState.OWNED, OwnerRef.solo(UUID.randomUUID()),
            Instant.now(), 100, RentTerms.formula(1.0))
        val regions = mockk<StallAccessRegions>()
        every { regions.at(any()) } answers {
            if (firstArg<Location>().blockX in 90..101) listOf(stall) else emptyList()
        }
        val access = mockk<StallAccessSettingsService>()
        every { access.current(stall) } returns StallAccessSettings.defaults(stall)
        every { access.allows("s", player.uniqueId, StallCapability.ENTRY) } returns false
        every { access.hasConfirmedEntryBlacklist("s", player.uniqueId) } returns true
        val staff = MockBukkit.createMockPlugin("EnthusiaStaff")
        var active = true
        server.servicesManager.register(
            StaffSessionService::class.java, StaffSessionService { it == player.uniqueId && active }, staff, ServicePriority.Normal,
        )
        val guard = StallEffectGuard(MockBukkit.createMockPlugin(), regions, access, StallAccessListener(regions, access))
        guard.reconcile(player)
        assertEquals(inside, player.location)

        active = false
        guard.reconcile(player)
        assertEquals(exit, player.location)

        player.teleport(inside)
        world.getBlockAt(102, 79, 100).type = Material.AIR
        world.getBlockAt(102, 80, 100).type = Material.AIR
        world.getBlockAt(103, 79, 100).type = Material.AIR
        guard.reconcile(player)
        assertEquals(inside, player.location)
        guard.close()
    }
}
