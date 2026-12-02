package net.badgersmc.em.infrastructure.persistence

import net.badgersmc.em.domain.stall.StallId
import net.badgersmc.nexus.persistence.DatabaseFactory
import net.badgersmc.nexus.persistence.DatabaseSpec
import net.badgersmc.nexus.persistence.MigrationRunner
import java.io.File
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class StallBaseRentMigrationTest {
    @Test
    fun `legacy rents use sign prices or matching auction floors and preserve ownership terms`() {
        val file = File.createTempFile("market-base-rent", ".db")
        val source = DatabaseFactory.open(DatabaseSpec.Sqlite(file))
        try {
            val runner = MigrationRunner(source, resourcePrefix = "migrations", classLoader = javaClass.classLoader)
            runner.runAll()
            source.connection.use { conn ->
                conn.createStatement().use { sql ->
                    sql.executeUpdate("ALTER TABLE stalls DROP COLUMN base_rent")
                    sql.executeUpdate("DELETE FROM schema_migration WHERE version = 41")
                    sql.executeUpdate("""
                        INSERT INTO stalls (id, region_id, world, state, owner_type, owner_id,
                            owner_since, winning_bid, rent_mode, rent_flat, next_rent_at)
                        VALUES ('sign','sign','world','OWNED','GUILD','guild-a',200,45000,'PURCHASE_PRICE',0,300),
                               ('auction','auction','world','GRACE','GUILD','guild-a',200,45000,'PURCHASE_PRICE',0,300),
                               ('flat','flat','world','OWNED','GUILD','guild-a',200,45000,'FLAT',90,300),
                               ('missing','missing','world','OWNED','GUILD','guild-a',200,45000,'PURCHASE_PRICE',0,300)
                    """.trimIndent())
                    sql.executeUpdate("INSERT INTO purchase_signs VALUES ('world',1,2,3,'sign',150)")
                    seedRentReceipts(sql)
                    sql.executeUpdate("""
                        INSERT INTO auctions (id, stall_id, state, start_at, end_at, starting_bid, high_bid_amount,
                            high_bidder, high_bid_guild_id, high_placed_at, anti_snipe_sec)
                        VALUES ('winning','auction','CLOSED',0,100,130,45000,'player','guild-a',90,0),
                               ('refunded','auction','CLOSED',0,100,500,45000,'player','guild-a',95,0),
                               ('other-buyer','auction','CLOSED',0,100,999,45000,'player','other-guild',99,0),
                               ('wrong-amount','missing','CLOSED',0,100,999,55000,'player','guild-a',99,0)
                    """.trimIndent())
                    sql.executeUpdate("""
                        INSERT INTO auction_payments (id, auction_id, purpose, payer_type, recipient, amount, status, next_attempt)
                        VALUES ('payment','refunded','REFUND','GUILD','guild-a',45000,'PAID',0)
                    """.trimIndent())
                }
            }

            assertEquals(listOf(41), runner.runAll().map { it.version })
            assertEquals(emptyList(), runner.runAll())
            val stalls = StallRepositorySql(source)
            for ((id, base) in mapOf("sign" to 150L, "auction" to 130L, "flat" to 90L, "missing" to 0L)) {
                val stall = assertNotNull(stalls.findById(StallId(id)))
                assertEquals(base, stall.rentPerDay, id)
                assertEquals(45_000L, stall.winningBid, id)
                assertEquals("guild-a", stall.owner.id, id)
                assertEquals(Instant.ofEpochMilli(300), stall.nextRentAt, id)
            }
            val prepaid = assertNotNull(stalls.findById(StallId("sign")))
            assertEquals(listOf(45_000L), stalls.futureRentPayments(prepaid, Instant.ofEpochMilli(250)))
            val existing = assertNotNull(stalls.findById(StallId("auction")))
            stalls.save(existing.copy(baseRent = 70))
            assertEquals(70L, stalls.findById(existing.id)?.rentPerDay)
        } finally {
            (source as? AutoCloseable)?.close()
            file.delete()
        }
    }

    private fun seedRentReceipts(sql: java.sql.Statement) {
        sql.executeUpdate("""
            INSERT INTO rent_ledger (stall_id, charged_at, amount, paid, payer_type, payer_id, covered_from, covered_until)
            VALUES ('sign',201,45000,1,'GUILD','guild-a',260,299),
                   ('sign',199,20000,1,'GUILD','guild-a',260,299),
                   ('sign',201,6000,1,'GUILD','guild-a',230,260),
                   ('sign',201,2000,0,'GUILD','guild-a',260,299),
                   ('sign',201,3000,1,'GUILD','guild-a',299,350)
        """.trimIndent())
    }
}
