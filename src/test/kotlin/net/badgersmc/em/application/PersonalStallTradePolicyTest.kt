package net.badgersmc.em.application

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import net.badgersmc.em.domain.guild.GuildTradePolicy
import net.badgersmc.em.domain.guild.GuildTradePolicyRepository
import net.badgersmc.em.domain.guild.PolicyKind
import net.badgersmc.em.domain.guild.tradePolicyScope
import net.badgersmc.em.domain.ports.GuildProvider
import net.badgersmc.em.domain.shop.SignDirection
import net.badgersmc.em.domain.stall.OwnerRef
import net.badgersmc.em.domain.stall.OwnerType
import net.badgersmc.em.domain.stall.Stall
import net.badgersmc.em.domain.stall.StallId
import net.badgersmc.em.domain.stall.StallRepository
import net.badgersmc.em.domain.stall.StallState
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class PersonalStallTradePolicyTest {
    private val owner = UUID.randomUUID()
    private val outsider = UUID.randomUUID()
    private val stall = Stall(StallId("stall4"), "stall4", "world", StallState.OWNED,
        OwnerRef(OwnerType.SOLO, owner.toString()), null, 50, mockk())
    private val scope = requireNotNull(stall.tradePolicyScope())
    private val policies = mockk<GuildTradePolicyRepository>(relaxed = true)
    private val guild = mockk<GuildProvider.GuildRef> { every { id } returns "buyers" }
    private val guilds = mockk<GuildProvider> { every { guildOf(outsider) } returns guild }
    private val stalls = mockk<StallRepository>()
    private val service = GuildTradePolicyService(policies, guilds, stalls)

    @Test
    fun `only the active personal owner can edit and stale menu grants fail`() {
        every { stalls.findById(stall.id) } returns stall
        assertEquals(GuildTradePolicyService.PolicyResult.Ok, service.setTariff(owner, scope, "buyers", 30))
        assertEquals(GuildTradePolicyService.PolicyResult.Denied, service.setEmbargo(outsider, scope, "buyers"))

        every { stalls.findById(stall.id) } returns stall.copy(owner = OwnerRef(OwnerType.SOLO, outsider.toString()))
        assertEquals(GuildTradePolicyService.PolicyResult.Denied, service.clear(owner, scope, "buyers"))
        verify(exactly = 1) { policies.upsert(GuildTradePolicy(scope, "buyers", PolicyKind.TARIFF, 30)) }
        verify(exactly = 0) { policies.delete(any(), any()) }
    }

    @Test
    fun `personal rules apply to its buyers while the owner and other ownership scopes remain separate`() {
        every { policies.find(scope, "buyers") } returns GuildTradePolicy(scope, "buyers", PolicyKind.TARIFF, 30)
        assertEquals(GuildTradePolicyService.TradeStance.Allowed(1.3), service.stanceFor(scope, outsider, SignDirection.SELL))
        assertEquals(GuildTradePolicyService.TradeStance.Allowed(0.7), service.stanceFor(scope, outsider, SignDirection.BUY))
        assertEquals(GuildTradePolicyService.TradeStance.Allowed(1.0), service.stanceFor(scope, outsider, SignDirection.TRADE))
        assertNull(service.policyToward(scope, owner))
        assertNotEquals(scope, stall.copy(id = StallId("stall7")).tradePolicyScope())
        assertNotEquals(scope, stall.copy(owner = OwnerRef(OwnerType.SOLO, outsider.toString())).tradePolicyScope())
        assertEquals("market-guild", stall.copy(owner = OwnerRef(OwnerType.GUILD, "market-guild")).tradePolicyScope())
        assertNull(stall.releaseOwnership().tradePolicyScope())
    }
}
