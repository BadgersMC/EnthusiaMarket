package net.badgersmc.em.application

import io.mockk.*
import net.badgersmc.em.config.EnthusiaMarketConfig
import net.badgersmc.em.domain.auction.*
import net.badgersmc.em.domain.offer.SellOfferRepository
import net.badgersmc.em.domain.ports.*
import net.badgersmc.em.domain.shop.ShopRepository
import net.badgersmc.em.domain.stall.*
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlin.test.*

class GuildAuctionTest {
    private val actor = UUID.randomUUID()
    private val secondActor = UUID.randomUUID()
    private val guildId = UUID.randomUUID().toString()
    private val auctions = mockk<AuctionRepository>(relaxed = true)
    private val stalls = mockk<StallRepository>(relaxed = true)
    private val guilds = mockk<GuildProvider>(relaxed = true)
    private val economy = mockk<EconomyProvider>(relaxed = true)
    private val regions = mockk<RegionMemberSync>(relaxed = true)
    private val limits = mockk<LimitResolutionService>()
    private val now = Instant.now()
    private var auction = Auction(AuctionId("a1"), StallId("s1"), AuctionState.OPEN, now, now.plusSeconds(3600), 100, null, Duration.ZERO, Duration.ZERO)
    private val stall = Stall(StallId("s1"), "s1", "world", StallState.AUCTIONING, OwnerRef.unowned(), null, 0, RentTerms.formula(1.0))
    private lateinit var service: AuctionLifecycleService

    @BeforeTest fun setup() {
        every { auctions.findById(auction.id) } answers { auction }
        every { auctions.save(any()) } answers { auction = firstArg() }
        every { auctions.findExpired() } answers { if (auction.state == AuctionState.OPEN) listOf(auction) else emptyList() }
        every { stalls.findById(stall.id) } returns stall
        every { stalls.all() } returns listOf(stall)
        every { guilds.guildById(guildId) } returns GuildProvider.GuildRef(guildId, "Guild")
        every { guilds.isMember(any(), guildId) } returns true
        every { guilds.hasShopPermission(any(), guildId, any()) } returns true
        every { guilds.bankWithdraw(guildId, any()) } returns true
        every { guilds.bankDeposit(guildId, any()) } returns true
        every { guilds.memberIds(guildId) } returns setOf(actor, secondActor)
        setupEconomyAndService()
    }

    @Test fun openingRoundAwardRecordsTheRoundWithTheGuildStall() {
        auction = auction.copy(openingRoundId = "new-market")
        val bid = AuctionLifecycleService.BidRequest(actor, 100, "ip", guildId)
        assertIs<AuctionResult.Success>(service.placeBid(auction.id, bid))

        service.settleExpired()

        verify(exactly = 1) {
            stalls.saveOpeningRoundGuildAward(match { it.owner == OwnerRef.guild(guildId) }, "new-market")
        }
        verify(exactly = 0) { guilds.bankDeposit(any(), any()) }
    }

    private fun setupEconomyAndService() {
        every { economy.withdraw(any(), any()) } returns true
        every { economy.deposit(any(), any()) } returns true
        every { limits.canClaim(any(), any(), any(), any()) } returns LimitResolutionService.ClaimDecision.Allowed
        every { limits.canClaimForGuild(any(), any(), any()) } returns LimitResolutionService.ClaimDecision.Allowed
        val ip = IpLimiter(EnthusiaMarketConfig())
        val offers = mockk<SellOfferRepository>(relaxed = true)
        every { offers.findByStall(any()) } returns null
        val shops = mockk<ShopRepository>(relaxed = true)
        every { shops.findByStall(any()) } returns emptyList()
        stubAuctionTransactions(auctions, stalls)
        service = AuctionLifecycleService(auctions, stalls, economy, EnthusiaMarketConfig(), limits, offers,
            shops, regions, StallOwnershipCounter(stalls), ip, lang = mockk(relaxed = true), guildProvider = guilds)
    }

    @Test fun `guild escrow and award never use personal funds`() {
        assertIs<AuctionResult.Success>(service.placeBid(auction.id, AuctionLifecycleService.BidRequest(actor, 100, "ip", guildId)))
        assertEquals(guildId, auction.highBid?.guildId)
        service.settleExpired()
        verify { guilds.bankWithdraw(guildId, 100) }
        verify(exactly = 0) { economy.withdraw(any(), any()) }
        verify { stalls.save(match { it.owner == OwnerRef.guild(guildId) && it.state == StallState.OWNED }) }
        verify { regions.syncGuildMembers("world", "s1", setOf(actor, secondActor)) }
    }

    @Test fun `different member rebidding for same guild charges delta`() {
        service.placeBid(auction.id, AuctionLifecycleService.BidRequest(actor, 100, "ip", guildId))
        service.placeBid(auction.id, AuctionLifecycleService.BidRequest(secondActor, 120, "ip", guildId))
        verify { guilds.bankWithdraw(guildId, 20) }
        verify(exactly = 0) { guilds.bankDeposit(any(), any()) }
    }

    @Test fun `different IPs cannot give one guild two leading bids`() {
        val secondAuction = auction.copy(id = AuctionId("a2"), stallId = StallId("s2"))
        every { auctions.findById(secondAuction.id) } returns secondAuction
        every { auctions.hasOtherOpenGuildBid(guildId, secondAuction.id) } answers {
            auction.state == AuctionState.OPEN && auction.highBid?.guildId == guildId
        }
        assertIs<AuctionResult.Success>(
            service.placeBid(auction.id, AuctionLifecycleService.BidRequest(actor, 100, "first-ip", guildId))
        )
        val nextBid = AuctionLifecycleService.BidRequest(secondActor, 100, "second-ip", guildId)
        assertEquals("Your guild is already leading another stall auction.",
            assertIs<AuctionResult.Failure>(service.placeBid(secondAuction.id, nextBid)).reason)
        verify(exactly = 1) { guilds.bankWithdraw(guildId, 100) }

        assertIs<AuctionResult.Success>(service.placeBid(auction.id, actor, 120, "first-ip"))
        assertIs<AuctionResult.Success>(service.placeBid(secondAuction.id, nextBid))
    }

    @Test fun `guild and personal bids still share the existing IP lock`() {
        val secondAuction = auction.copy(id = AuctionId("a2"), stallId = StallId("s2"))
        every { auctions.findById(secondAuction.id) } returns secondAuction
        assertIs<AuctionResult.Success>(
            service.placeBid(auction.id, AuctionLifecycleService.BidRequest(actor, 100, "shared", guildId))
        )
        val result = service.placeBid(secondAuction.id, secondActor, 100, "shared")
        assertEquals("You already have an active bid on another auction.", assertIs<AuctionResult.Failure>(result).reason)
        verify(exactly = 0) { economy.withdraw(any(), any()) }
    }

    @Test fun `opening round winner is blocked before charge and refunded if already leading at settlement`() {
        auction = auction.copy(openingRoundId = "new-market")
        val bid = AuctionLifecycleService.BidRequest(actor, 100, "ip", guildId)
        assertIs<AuctionResult.Success>(service.placeBid(auction.id, bid))
        every { auctions.hasGuildOpeningRoundWin("new-market", guildId) } returns true

        val secondAuction = auction.copy(id = AuctionId("a2"), stallId = StallId("s2"), highBid = null)
        every { auctions.findById(secondAuction.id) } returns secondAuction
        val result = service.placeBid(secondAuction.id, bid.copy(actor = secondActor, ip = "other-ip"))
        assertEquals("Your guild has already won a stall in this opening round.",
            assertIs<AuctionResult.Failure>(result).reason)
        verify(exactly = 1) { guilds.bankWithdraw(guildId, 100) }

        service.settleExpired()
        verify(exactly = 1) { guilds.bankDeposit(guildId, 100) }
        verify(exactly = 0) { stalls.saveOpeningRoundGuildAward(any(), any()) }
    }

    @Test fun `switching same actor from guild to personal refunds guild`() {
        service.placeBid(auction.id, AuctionLifecycleService.BidRequest(actor, 100, "ip", guildId))
        service.placeBid(auction.id, actor, 120, "ip")
        verify { economy.withdraw(actor, 120) }
        verify { guilds.bankDeposit(guildId, 100) }
    }

    @Test fun `failed auction save refunds the original guild payer`() {
        every { auctions.save(any()) } throws IllegalStateException("disk")
        assertIs<AuctionResult.Failure>(service.placeBid(auction.id, AuctionLifecycleService.BidRequest(actor, 100, "ip", guildId)))
        verify { guilds.bankDeposit(guildId, 100) }
        verify(exactly = 0) { economy.deposit(actor, any()) }
    }

    @Test fun `revoked guild authority closes and refunds without award`() {
        service.placeBid(auction.id, AuctionLifecycleService.BidRequest(actor, 100, "ip", guildId))
        every { guilds.isMember(actor, guildId) } returns false
        service.settleExpired()
        assertEquals(AuctionState.CLOSED, auction.state)
        verify { guilds.bankDeposit(guildId, 100) }
        verify(exactly = 0) { stalls.save(match { it.owner.type == OwnerType.GUILD }) }
        service.settleExpired()
        verify(exactly = 1) { guilds.bankDeposit(guildId, 100) }
    }

    @Test fun `unauthorised guild bids never move money`() {
        every { guilds.hasShopPermission(actor, guildId, any()) } returns false
        assertIs<AuctionResult.Failure>(service.placeBid(auction.id, AuctionLifecycleService.BidRequest(actor, 100, "ip", guildId)))
        verify(exactly = 0) { guilds.bankWithdraw(any(), any()) }
    }

    @Test fun `a guild at its stall cap cannot bid and is never charged (REQ-399)`() {
        every { guilds.extraGuildStalls(guildId) } returns 1
        every { limits.canClaimForGuild(actor, 0, 1) } returns LimitResolutionService.ClaimDecision.Rejected.GuildCapReached(2)
        val result = service.placeBid(auction.id, AuctionLifecycleService.BidRequest(actor, 100, "ip", guildId))
        assertEquals("Your guild already owns its stall limit (2)", assertIs<AuctionResult.Failure>(result).reason)
        verify(exactly = 0) { guilds.bankWithdraw(any(), any()) }
    }

    @Test fun `personal stall owner may bid personally but a permitted teammate must place the guild bid`() {
        every { stalls.all() } returns listOf(stall, personalStall(StallState.OWNED))
        val request = AuctionLifecycleService.BidRequest(actor, 100, "owner-ip", guildId)
        assertContains(assertIs<AuctionResult.Failure>(service.placeBid(auction.id, request)).reason, "personal stall")
        verify(exactly = 0) { guilds.bankWithdraw(any(), any()) }

        assertIs<AuctionResult.Success>(service.placeBid(auction.id, actor, 100, "owner-ip"))
        assertIs<AuctionResult.Success>(service.placeBid(auction.id, request.copy(actor = secondActor, amount = 120, ip = "teammate-ip")))
        verify { economy.withdraw(actor, 100) }
        verify { guilds.bankWithdraw(guildId, 120) }
    }

    @Test fun `seller-owned auction still counts as a personal stall for guild bids`() {
        every { stalls.all() } returns listOf(stall, personalStall(StallState.AUCTIONING))
        val request = AuctionLifecycleService.BidRequest(actor, 100, "ip", guildId)
        assertIs<AuctionResult.Failure>(service.placeBid(auction.id, request))
        verify(exactly = 0) { guilds.bankWithdraw(any(), any()) }
    }

    @Test fun `refunds a guild bid at settlement when its bidder acquired a personal stall`() {
        val request = AuctionLifecycleService.BidRequest(actor, 100, "ip", guildId)
        assertIs<AuctionResult.Success>(service.placeBid(auction.id, request))
        every { stalls.all() } returns listOf(stall, personalStall(StallState.GRACE))

        service.settleExpired()
        service.settleExpired()

        assertEquals(AuctionState.CLOSED, auction.state)
        verify(exactly = 1) { guilds.bankDeposit(guildId, 100) }
        verify(exactly = 0) { stalls.save(match { it.owner.type == OwnerType.GUILD }) }
    }

    private fun personalStall(state: StallState): Stall = stall.copy(
        id = StallId("personal"), regionId = "personal", state = state, owner = OwnerRef.solo(actor),
    )
}
