package net.badgersmc.em.infrastructure.persistence

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import net.badgersmc.em.domain.shop.Shop
import net.badgersmc.em.domain.shop.SignDirection
import net.badgersmc.em.domain.stall.OwnerRef
import net.badgersmc.em.domain.stall.RentPayment
import net.badgersmc.em.domain.stall.RentTerms
import net.badgersmc.em.domain.stall.Stall
import net.badgersmc.em.domain.stall.StallId
import net.badgersmc.em.domain.stall.StallRepository
import net.badgersmc.em.domain.stall.StallState
import java.time.Instant
import java.util.UUID
import javax.sql.DataSource
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StallRepositorySqlTest {
    private lateinit var ds: HikariDataSource
    private lateinit var repo: StallRepositorySql

    @BeforeTest fun setUp() {
        ds = HikariDataSource(HikariConfig().apply {
            jdbcUrl = "jdbc:sqlite::memory:"
            maximumPoolSize = 1
        })
        net.badgersmc.nexus.persistence.MigrationRunner(ds, "migrations", this::class.java.classLoader).runAll()
        repo = StallRepositorySql(ds)
    }

    @AfterTest fun tearDown() { ds.close() }

    private fun newUnowned(id: String, region: String = id) = Stall(
        id = StallId(id),
        regionId = region,
        world = "world",
        state = StallState.UNOWNED,
        owner = OwnerRef.unowned(),
        ownerSince = null,
        winningBid = 0L,
        rentTerms = RentTerms.formula(1.0)
    )

    @Test fun `create then findById round-trips`() {
        val s = newUnowned("stall_01")
        repo.create(s)
        val found = repo.findById(StallId("stall_01"))
        assertNotNull(found)
        assertEquals(s.regionId, found.regionId)
        assertEquals(StallState.UNOWNED, found.state)
    }

    @Test fun `reloaded transfer drops former delegation and preserves the new owners later additions`() {
        val oldOwner = UUID.randomUUID()
        val oldMember = UUID.randomUUID()
        val buyer = UUID.randomUUID()
        val newMember = UUID.randomUUID()
        val held = newUnowned("transferred").copy(
            state = StallState.OWNED, owner = OwnerRef.solo(oldOwner), members = setOf(oldMember),
        )
        repo.create(held)
        val at = java.time.Instant.parse("2026-10-19T12:00:00Z")
        repo.save(held.awardTo(OwnerRef.solo(buyer), 100, at, at.plusSeconds(86400)))
        val reloaded = assertNotNull(StallRepositorySql(ds).findById(held.id))
        assertEquals(OwnerRef.solo(buyer), reloaded.owner)
        assertEquals(emptySet(), reloaded.members)
        val guilds = io.mockk.mockk<net.badgersmc.em.domain.ports.GuildProvider>(relaxed = true)
        kotlin.test.assertFalse(reloaded.canManage(oldOwner, guilds))
        kotlin.test.assertFalse(reloaded.canManage(oldMember, guilds))
        repo.save(reloaded.addMember(newMember))
        val current = assertNotNull(StallRepositorySql(ds).findById(held.id))
        val regions = io.mockk.mockk<net.badgersmc.em.domain.ports.RegionMemberSync>(relaxed = true)
        val sync = net.badgersmc.em.application.StallRegionAccessService(
            guilds, regions, net.badgersmc.em.domain.ports.MarketMutationGate.Open,
        )
        repeat(2) { kotlin.test.assertTrue(sync.sync(current)) }
        io.mockk.verify(exactly = 2) { regions.setOwner("world", "transferred", buyer) }
        io.mockk.verify(exactly = 2) { regions.addMember("world", "transferred", newMember) }
        io.mockk.verify(exactly = 0) { regions.addMember(any(), any(), oldMember) }
        assertEquals(setOf(newMember), assertNotNull(repo.findById(held.id)).members)
    }


    @Test fun `converting in both directions preserves tenancy and shops and revokes old access`() {
        val originalOwner = UUID.randomUUID()
        val formerDelegate = UUID.randomUUID()
        val recipient = UUID.randomUUID()
        val guild = OwnerRef.guild(UUID.randomUUID().toString())
        val since = Instant.parse("2026-10-19T12:00:00Z")
        val held = newUnowned("stall4").awardTo(OwnerRef.solo(originalOwner), 6000L, since, since.plusSeconds(86400), 50)
            .addMember(formerDelegate)
        repo.create(held)
        repo.savePaidExtension(held, RentPayment(held.owner, 7, since, since.plusSeconds(10)))
        val shops = ShopRepositorySql(ds)
        val shop = shops.upsert(conversionShop(held, formerDelegate))
        val admin = shops.upsert(conversionShop(held, formerDelegate).copy(signX = 3, adminShop = true))

        assertTrue(repo.convertOwnership(held, guild, since))
        val converted = assertNotNull(repo.findById(held.id))
        assertEquals(held.copy(owner = guild, members = emptySet(), moderationRevision = 1), converted)
        assertEquals(shop.copy(trusted = emptySet()), shops.findById(shop.id))

        assertFalse(repo.convertOwnership(held, guild, since))
        assertFalse(repo.convertOwnership(converted, OwnerRef.solo(recipient), since.plusSeconds(86_399)))
        assertTrue(repo.convertOwnership(converted, OwnerRef.solo(recipient), since.plusSeconds(86_400)))
        assertEquals(held.copy(owner = OwnerRef.solo(recipient), members = emptySet(), moderationRevision = 2),
            repo.findById(held.id))
        assertEquals(shop.copy(owner = recipient, trusted = emptySet()), shops.findById(shop.id))
        assertEquals(admin, shops.findById(admin.id))
        assertEquals(listOf(7L), repo.futureRentPayments(assertNotNull(repo.findById(held.id)), since.plusSeconds(5)))
        assertEquals(held.owner, repo.conversionRecord(held.id)?.originalOwner)

        val final = assertNotNull(repo.findById(held.id))
        val refunds = mapOf(held.owner to 50L, guild to 100L)
        assertFalse(repo.sellbackWithRefunds(converted, refunds))
        assertTrue(repo.sellbackWithRefunds(final, refunds))
        assertFalse(repo.sellbackWithRefunds(final, refunds))
        assertEquals(StallState.UNOWNED, repo.findById(held.id)?.state)
        val pending = AuctionPaymentSql(ds).pendingPayments(since.toEpochMilli())
        assertEquals(refunds, pending.associate { it.recipient to it.amount })
        assertTrue(pending.all { it.purpose == "RENT_REFUND" })
    }

    @Test fun `unsupported barter leaves both stall and shop untouched`() {
        val held = newUnowned("stall5").copy(
            state = StallState.OWNED, owner = OwnerRef.solo(UUID.randomUUID()),
        )
        repo.create(held)
        val shops = ShopRepositorySql(ds)
        val barter = shops.upsert(conversionShop(held, UUID.randomUUID()).copy(direction = SignDirection.TRADE))
        assertFalse(repo.convertOwnership(held, OwnerRef.guild(UUID.randomUUID().toString())))
        assertEquals(held, repo.findById(held.id))
        assertEquals(barter, shops.findById(barter.id))
    }

    private fun conversionShop(stall: Stall, creator: UUID) = Shop(
        stallId = stall.id.value, owner = creator, signWorld = "world", signX = 0, signY = 64, signZ = 0,
        containerWorld = "world", containerX = 1, containerY = 64, containerZ = 0,
        sellItem = "sample item", sellAmount = 64, costItem = "sample currency", costAmount = 12,
        trusted = setOf(UUID.randomUUID()), stockCount = 192, frozen = true,
    )

    @Test fun `unknown id returns null`() {
        assertNull(repo.findById(StallId("nope")))
    }

    @Test fun `delete removes only an unowned stall with no references`() {
        val stall = newUnowned("delete-me")
        repo.create(stall)
        assertEquals(StallRepository.DeleteResult.DELETED, repo.deleteIfUnowned(stall.id))
        assertNull(repo.findById(stall.id))
    }

    @Test fun `delete refuses owned stall`() {
        val stall = newUnowned("owned").copy(state = StallState.OWNED, owner = OwnerRef.solo(UUID.randomUUID()))
        repo.create(stall)
        assertEquals(StallRepository.DeleteResult.NOT_UNOWNED, repo.deleteIfUnowned(stall.id))
        assertNotNull(repo.findById(stall.id))
    }

    @Test fun `delete refuses stalls with retained references`() {
        val stall = newUnowned("referenced")
        repo.create(stall)
        ds.connection.use { conn -> conn.prepareStatement(
            "INSERT INTO favorites (player_uuid, stall_id, favorited_at) VALUES (?, ?, ?)"
        ).use { ps ->
            ps.setString(1, UUID.randomUUID().toString())
            ps.setString(2, stall.id.value)
            ps.setLong(3, 1)
            ps.executeUpdate()
        } }
        assertEquals(StallRepository.DeleteResult.REFERENCED, repo.deleteIfUnowned(stall.id))
        assertNotNull(repo.findById(stall.id))
    }

    @Test fun `byState filters correctly`() {
        repo.create(newUnowned("s1"))
        repo.create(newUnowned("s2").copy(state = StallState.OWNED, winningBid = 500L))
        val unowned = repo.byState(StallState.UNOWNED)
        assertEquals(1, unowned.size)
        assertEquals("s1", unowned[0].id.value)
    }

    @Test fun `save updates state and bid`() {
        val s = newUnowned("s1")
        repo.create(s)
        val updated = s.copy(state = StallState.OWNED, winningBid = 1234L)
        repo.save(updated)
        repo.save(updated.copy(winningBid = 2345L))
        val found = repo.findById(StallId("s1"))!!
        assertEquals(StallState.OWNED, found.state)
        assertEquals(2345L, found.winningBid)
        assertEquals(s.moderationRevision, found.moderationRevision)
    }

    // --- REQ-200 / REQ-201 — members + maxMembers persistence ---

    @Test fun `members and maxMembers round-trip through create + findById`() {
        val a = UUID.randomUUID()
        val b = UUID.randomUUID()
        val s = newUnowned("s1").copy(members = setOf(a, b), maxMembers = 5)
        repo.create(s)

        val found = repo.findById(StallId("s1"))!!
        assertEquals(setOf(a, b), found.members)
        assertEquals(5, found.maxMembers)
    }

    @Test fun `default members is empty and default maxMembers is -1 after migration`() {
        // Existing rows migrated forward should default to "" / -1.
        val s = newUnowned("s1")
        repo.create(s)
        val found = repo.findById(StallId("s1"))!!
        assertEquals(emptySet(), found.members)
        assertEquals(-1, found.maxMembers)
    }

    @Test fun `save persists member roster mutations`() {
        val s = newUnowned("s1")
        repo.create(s)
        val player = UUID.randomUUID()
        repo.save(s.addMember(player))

        val reloaded = repo.findById(StallId("s1"))!!
        assertEquals(setOf(player), reloaded.members)
    }
}
