package net.badgersmc.em.infrastructure.persistence

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import io.mockk.mockk
import net.badgersmc.em.application.ShopAccessPolicy
import net.badgersmc.em.application.StallSellbackService
import net.badgersmc.em.config.EnthusiaMarketConfig
import net.badgersmc.em.domain.ports.GuildProvider
import net.badgersmc.em.domain.shop.Shop
import net.badgersmc.em.domain.stall.OwnerRef
import net.badgersmc.em.domain.stall.RentTerms
import net.badgersmc.em.domain.stall.Stall
import net.badgersmc.em.domain.stall.StallId
import net.badgersmc.em.domain.stall.StallState
import net.badgersmc.nexus.persistence.MigrationRunner
import java.time.Instant
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SellbackShopRetentionTest {
    @Test fun `normal sellback removes and counts only the previous tenants shops`() {
        HikariDataSource(HikariConfig().apply {
            jdbcUrl = "jdbc:sqlite::memory:"
            maximumPoolSize = 1
        }).use { ds ->
            MigrationRunner(ds, "migrations", this::class.java.classLoader).runAll()
            val stalls = StallRepositorySql(ds)
            val shops = ShopRepositorySql(ds)
            val tenant = UUID.randomUUID()
            val staff = UUID.randomUUID()
            val stall = Stall(StallId("market1"), "market1", "world", StallState.OWNED,
                OwnerRef.solo(tenant), Instant.now(), 300, RentTerms.formula(1.0), baseRent = 100)
            stalls.create(stall)
            val normal = shops.upsert(Shop(
                stallId = stall.id.value, owner = tenant, signWorld = "world", signX = 1, signY = 64, signZ = 0,
                containerWorld = "world", containerX = 1, containerY = 63, containerZ = 0,
                sellItem = "item", sellAmount = 1, costItem = "cost", costAmount = 10,
            ))
            val admin = shops.upsert(normal.copy(id = 0, owner = staff, adminShop = true, signX = 2, containerX = 2))
            val guilds = mockk<GuildProvider>(relaxed = true)
            val service = StallSellbackService(stalls, shops, SellOfferRepositorySql(ds), mockk(relaxed = true),
                guilds, EnthusiaMarketConfig(), mockk(relaxed = true), ipLimiter = mockk(relaxed = true))

            val quote = assertIs<StallSellbackService.QuoteResult.Ok>(service.quote(stall.id, tenant)).quote
            val sold = assertIs<StallSellbackService.ExecuteResult.Sold>(service.execute(stall.id, tenant))

            assertEquals(StallState.UNOWNED, stalls.findById(stall.id)?.state)
            val reloaded = ShopRepositorySql(ds)
            assertNull(reloaded.findById(normal.id))
            val retained = assertNotNull(reloaded.findBySign("world", 2, 64, 0), "Admin shop must survive sellback")
            assertEquals(admin, retained)
            assertTrue(ShopAccessPolicy(stalls, guilds).allows(retained, staff, GuildProvider.GuildPermission.MANAGE_SHOPS))
            assertEquals(1, quote.shopCount)
            assertEquals(1, sold.shopsWiped)
        }
    }
}
