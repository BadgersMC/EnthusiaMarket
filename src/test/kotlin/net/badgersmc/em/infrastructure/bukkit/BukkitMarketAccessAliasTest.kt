package net.badgersmc.em.infrastructure.bukkit

import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import net.badgersmc.em.application.LimitResolutionService
import net.badgersmc.em.config.EnthusiaMarketConfig
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.permissions.PermissionAttachmentInfo
import java.util.UUID
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class BukkitMarketAccessAliasTest {
    private val id = UUID.randomUUID()
    private val player = mockk<Player>()
    private val canonical = "enthusiamarket.limit.market1"
    private val legacy = "arm.member.limit.market1"
    private val config = EnthusiaMarketConfig().apply {
        defaultStallLimit = 0
        limits["market1"] = EnthusiaMarketConfig.LimitGroup().apply {
            total = 3
            regionkinds["shop"] = 1
        }
        limits["market2"] = EnthusiaMarketConfig.LimitGroup().apply { total = 7 }
    }
    private val service = LimitResolutionService(config, BukkitPermissionChecker())

    @BeforeTest fun onlinePlayer() {
        mockkStatic(Bukkit::class)
        every { Bukkit.getPlayer(id) } returns player
        every { player.hasPermission(any<String>()) } returns false
        every { player.isPermissionSet(canonical) } returns false
        every { player.effectivePermissions } returns emptySet()
    }

    @AfterTest fun resetBukkit() = unmockkStatic(Bukkit::class)

    private fun entry(node: String, granted: Boolean) = PermissionAttachmentInfo(player, node, null, granted)

    private fun grantLegacy() {
        every { player.hasPermission(legacy) } returns true
        every { player.effectivePermissions } returns setOf(entry(legacy, true))
    }

    @Test fun `exact legacy reward uses the configured caps through normal stall claim policy`() {
        grantLegacy()
        assertEquals(LimitResolutionService.EffectiveLimits(3, mapOf("shop" to 1)), service.effectiveLimits(id))
        assertEquals(LimitResolutionService.ClaimDecision.Allowed, service.canClaim(id, "shop", 0, 0))
        assertEquals(LimitResolutionService.ClaimDecision.Rejected.KindCapReached("shop", 1), service.canClaim(id, "shop", 1, 1))
        assertEquals(LimitResolutionService.ClaimDecision.Rejected.TotalCapReached(3), service.canClaim(id, "other", 3, 0))
    }

    @Test fun `missing configured group never checks legacy permission even if granted`() {
        grantLegacy()
        config.limits.remove("market1")
        assertEquals(0, service.effectiveLimits(id).total)
        verify(exactly=0) { player.hasPermission(legacy) }
    }

    @Test fun `other legacy groups and wildcard-only legacy matches do not count`() {
        every { player.hasPermission(legacy) } returns true
        every { player.effectivePermissions } returns setOf(entry("arm.member.limit.*", true), entry("arm.member.limit.market2", true))
        assertEquals(0, service.effectiveLimits(id).total)
        verify(exactly=0) { player.hasPermission("arm.member.limit.market2") }
    }

    @Test fun `canonical denial wins while a canonical grant needs no legacy permission`() {
        grantLegacy()
        every { player.isPermissionSet(canonical) } returns true
        assertEquals(0, service.effectiveLimits(id).total)
        every { player.hasPermission(canonical) } returns true
        assertEquals(3, service.effectiveLimits(id).total)
        verify(exactly=0) { player.hasPermission(legacy) }
    }

    @Test fun `an explicit denied entry cannot be mistaken for an exact grant`() {
        grantLegacy()
        every { player.effectivePermissions } returns setOf(entry(legacy, true), entry(canonical, false))
        assertEquals(0, service.effectiveLimits(id).total)
        every { player.effectivePermissions } returns setOf(entry(legacy, true), entry(legacy, false))
        assertEquals(0, service.effectiveLimits(id).total)
    }

    @Test fun `existing group grants retain best per dimension with the alias`() {
        grantLegacy()
        every { player.hasPermission("enthusiamarket.limit.market2") } returns true
        assertEquals(LimitResolutionService.EffectiveLimits(7, mapOf("shop" to 1)), service.effectiveLimits(id))
    }

    @Test fun `legacy revoke and offline lookup cannot retain an earlier limit grant`() {
        grantLegacy()
        assertEquals(3, service.effectiveLimits(id).total)
        every { player.hasPermission(legacy) } returns false
        assertEquals(0, service.effectiveLimits(id).total)
        grantLegacy()
        every { Bukkit.getPlayer(id) } returns null
        assertEquals(0, service.effectiveLimits(id).total)
    }
}
