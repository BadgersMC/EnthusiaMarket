package net.badgersmc.em.application

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import net.badgersmc.em.config.EnthusiaMarketConfig
import net.badgersmc.em.domain.auction.AuctionRepository
import net.badgersmc.em.domain.offer.SellOfferRepository
import net.badgersmc.em.domain.ports.GuildProvider
import net.badgersmc.em.domain.ports.MarketModerationPolicy
import net.badgersmc.em.domain.ports.MarketMutationGate
import net.badgersmc.em.domain.ports.RegionMemberSync
import net.badgersmc.em.domain.shop.ShopLocationIndex
import net.badgersmc.em.domain.shop.ShopRepository
import net.badgersmc.em.domain.stall.OwnerRef
import net.badgersmc.em.domain.stall.RentTerms
import net.badgersmc.em.domain.stall.Stall
import net.badgersmc.em.domain.stall.StallId
import net.badgersmc.em.domain.stall.StallRepository
import net.badgersmc.em.domain.stall.StallState
import java.time.Instant
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class StallConversionServiceTest {
    private val actor = UUID.randomUUID()
    private val guild = GuildProvider.GuildRef(UUID.randomUUID().toString(), "Example Guild")
    private val stall = Stall(
        StallId("stall4"), "stall4", "world", StallState.OWNED, OwnerRef.solo(actor), null, 500,
        RentTerms.formula(1.0), members = setOf(UUID.randomUUID()), baseRent = 50,
    )
    private val stalls = mockk<StallRepository>(relaxed = true) {
        every { findById(stall.id) } returns stall
    }
    private val guilds = mockk<GuildProvider>(relaxed = true) {
        every { guildOf(actor) } returns guild
        every { guildById(guild.id) } returns guild
        every { isMember(actor, guild.id) } returns true
        every { memberIds(guild.id) } returns setOf(actor)
        every { hasShopPermission(actor, guild.id, GuildProvider.GuildPermission.MANAGE_SHOPS) } returns true
    }
    private val regions = mockk<RegionMemberSync>(relaxed = true)
    private val limiter = IpLimiter(EnthusiaMarketConfig().apply { ipLimiter.oneStallPerIp = true })
    private val service = StallConversionService(
        stalls, mockk<ShopRepository>(relaxed = true), mockk<ShopLocationIndex>(), guilds,
        LimitResolutionService(EnthusiaMarketConfig(), mockk(relaxed = true)), StallOwnershipCounter(stalls),
        mockk<SellOfferRepository> { every { findByStall(any()) } returns null },
        mockk<AuctionRepository>(relaxed = true), limiter, MarketModerationPolicy.AllowAll,
        MarketMutationGate.Open, regions,
    )

    @Test fun `conversion needs a quote and a lost race restores personal access`() {
        val ip = "192.0.2.1"
        assertTrue(limiter.tryClaimStall(ip, stall.owner.id))
        assertIs<StallConversionService.Result.Rejected>(service.confirm(stall.id, actor, ip))
        assertIs<StallConversionService.Result.Ready>(service.preview(stall.id, actor))
        assertIs<StallConversionService.Result.Rejected>(service.confirm(stall.id, actor, ip))
        verify(exactly = 1) { stalls.convertOwnership(stall, OwnerRef.guild(guild.id), any()) }
        verify { regions.syncGuildMembers("world", "stall4", setOf(actor)) }
        verify { regions.setOwner("world", "stall4", actor) }
        verify { regions.addMember("world", "stall4", stall.members.single()) }
        assertTrue(limiter.transferStall(ip, stall.owner.id, guild.id).allowed)
    }

    @Test fun `personal prepaid rent carries forward to the guild`() {
        val paidThrough = Instant.now().plusSeconds(3 * 86_400L)
        val paidStall = stall.copy(nextRentAt = paidThrough)
        every { stalls.findById(stall.id) } returns paidStall
        every { stalls.convertOwnership(paidStall, OwnerRef.guild(guild.id), any()) } returns true
        val preview = assertIs<StallConversionService.Result.Ready>(service.preview(stall.id, actor))
        val converted = assertIs<StallConversionService.Result.Converted>(service.confirm(stall.id, actor, "192.0.2.1"))
        assertEquals(paidThrough, preview.plan.stall.nextRentAt)
        assertEquals(paidThrough, converted.plan.stall.nextRentAt)
        verify(exactly = 1) { stalls.convertOwnership(paidStall, OwnerRef.guild(guild.id), any()) }
    }

    @Test fun `only the owning guild leader can convert to personal and prepaid time carries forward`() {
        val paidThrough = Instant.now().plusSeconds(2 * 86_400L)
        val guildStall = stall.copy(owner = OwnerRef.guild(guild.id), members = emptySet(), nextRentAt = paidThrough)
        every { guilds.guildOf(actor) } returns GuildProvider.GuildRef(UUID.randomUUID().toString(), "Other Guild")
        every { stalls.findById(stall.id) } returns guildStall
        every { guilds.visualById(guild.id) } returns GuildProvider.GuildVisual(UUID.randomUUID(), null)
        assertIs<StallConversionService.Result.Rejected>(service.preview(stall.id, actor))
        every { guilds.visualById(guild.id) } returns GuildProvider.GuildVisual(actor, null)
        val preview = assertIs<StallConversionService.Result.Ready>(service.preview(stall.id, actor))
        assertEquals(paidThrough, preview.plan.stall.nextRentAt)
        assertTrue(limiter.tryClaimStall("192.0.2.2", guild.id))
        every { stalls.convertOwnership(guildStall, OwnerRef.solo(actor), any()) } returns true
        assertIs<StallConversionService.Result.Converted>(service.confirm(stall.id, actor, "192.0.2.1"))
        assertTrue(limiter.tryClaimStall("192.0.2.2", UUID.randomUUID().toString()))
        verify { regions.setOwner("world", "stall4", actor) }
        verify { stalls.onExternalStateCommit(stall.id) }
    }
}
