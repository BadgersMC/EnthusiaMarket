package net.badgersmc.em.infrastructure.persistence

import net.badgersmc.em.domain.shop.PriceStats
import net.badgersmc.em.domain.shop.PendingShopSales
import net.badgersmc.em.domain.shop.ShopTransaction
import net.badgersmc.em.domain.shop.ShopTransactionRepository
import net.badgersmc.em.domain.shop.ShopSaleAttribution
import net.badgersmc.em.domain.shop.WebsiteSaleFacts
import net.badgersmc.em.domain.shop.SignDirection
import net.badgersmc.nexus.annotations.Repository
import net.badgersmc.em.domain.shop.ShopHistoryWindow
import java.sql.ResultSet
import java.util.UUID
import javax.sql.DataSource

@Repository
class ShopTransactionRepositorySql(private val ds: DataSource) : ShopTransactionRepository {

    override fun record(tx: ShopTransaction): ShopTransaction {
        return ds.connection.use { c -> insert(c, tx) }
    }

    override fun recordOnce(recordingId: UUID, tx: ShopTransaction) = recordInternal(recordingId, tx, null)

    override fun recordAttributedOnce(recordingId: UUID, tx: ShopTransaction, attribution: ShopSaleAttribution) =
        recordInternal(recordingId, tx, attribution)

    private fun recordInternal(recordingId: UUID, tx: ShopTransaction, attribution: ShopSaleAttribution?) {
        ds.connection.use { connection ->
            connection.autoCommit = false
            try {
                if (!hasReceipt(connection, recordingId)) {
                    insertWithReceipt(connection, recordingId, tx, attribution)
                }
                connection.commit()
            } catch (failure: Exception) {
                try { connection.rollback() } catch (rollback: java.sql.SQLException) { failure.addSuppressed(rollback) }
                // Leave ambiguous commits for replay on a fresh connection, never guess success.
                throw failure
            }
        }
    }

    private fun insertWithReceipt(connection: java.sql.Connection, recordingId: UUID, tx: ShopTransaction, attribution: ShopSaleAttribution?) {
        connection.prepareStatement(
            "INSERT INTO shop_history_receipts (recording_id, recorded_at) VALUES (?, ?)"
        ).use { statement ->
            statement.setString(1, recordingId.toString())
            statement.setLong(2, tx.createdAt)
            statement.executeUpdate()
        }
        val stored = insert(connection, tx, attribution)
        if (attribution?.publicCashEligible == true) archiveSale(connection, recordingId, stored, attribution)
    }

    private fun archiveSale(connection: java.sql.Connection, recordingId: UUID, tx: ShopTransaction, attribution: ShopSaleAttribution) {
        val facts = WebsiteSaleFacts(tx.direction, tx.totalPrice, tx.quantity, attribution.stallId,
            cashCurrencyVerified = true, adminShop = false, ownShop = tx.owner == tx.buyer,
            modifiedItem = false, guildOwned = attribution.guildId != null, guildMemberBuyer = attribution.awardOwner?.let { false })
        try {
            WebsiteSalesArchiveSql(ds).insert(connection, tx.id, recordingId, facts, tx.item, attribution.guildId?.let { attribution.awardOwner?.name },
                tx.createdAt, attribution.awardOwner)
        } catch (_: IllegalArgumentException) {
            connection.prepareStatement("INSERT INTO website_sales_rejections (recording_id,reason,recorded_at) VALUES (?,?,?)").use { rejected ->
                rejected.setString(1, recordingId.toString())
                rejected.setString(2, "invalid_public_projection")
                rejected.setLong(3, tx.createdAt)
                rejected.executeUpdate()
            }
        }
    }

    private fun hasReceipt(connection: java.sql.Connection, recordingId: UUID): Boolean =
        connection.prepareStatement("SELECT recording_id FROM shop_history_receipts WHERE recording_id = ?").use {
            it.setString(1, recordingId.toString())
            it.executeQuery().use { rows -> rows.next() }
        }

    private fun insert(c: java.sql.Connection, tx: ShopTransaction, attribution: ShopSaleAttribution? = null): ShopTransaction {
            c.prepareStatement(
                """INSERT INTO shop_transactions
                   (shop_id, owner, buyer, direction, item, quantity, total_price, created_at, notified, sale_stall_id, sale_guild_id, item_contents)
                   VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                java.sql.Statement.RETURN_GENERATED_KEYS,
            ).use { ps ->
                ps.setLong(1, tx.shopId)
                ps.setString(2, tx.owner.toString())
                ps.setString(3, tx.buyer.toString())
                ps.setString(4, tx.direction.name)
                ps.setString(5, tx.item)
                ps.setInt(6, tx.quantity)
                ps.setLong(7, tx.totalPrice)
                ps.setLong(8, tx.createdAt)
                ps.setBoolean(9, tx.notified)
                ps.setString(10, attribution?.stallId)
                ps.setString(11, attribution?.guildId?.toString())
                ps.setString(12, tx.contents)
                ps.executeUpdate()
                val id = ps.generatedKeys.use {
                    if (it.next()) it.getLong(1)
                    else error("ShopTransactionRepositorySql.record: no generated key returned")
                }
                return tx.copy(id = id)
            }
    }

    override fun findByOwner(owner: UUID, limit: Int, offset: Int): List<ShopTransaction> {
        ds.connection.use { c ->
            c.prepareStatement(
                """SELECT * FROM shop_transactions WHERE owner = ?
                   ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?"""
            ).use { ps ->
                ps.setString(1, owner.toString())
                ps.setInt(2, limit)
                ps.setInt(3, offset)
                ps.executeQuery().use { rs ->
                    val out = mutableListOf<ShopTransaction>()
                    while (rs.next()) out += map(rs)
                    return out
                }
            }
        }
    }

    override fun findByOwnerOrBuyer(player: UUID, limit: Int, offset: Int): List<ShopTransaction> {
        ds.connection.use { c ->
            c.prepareStatement(
                """SELECT * FROM shop_transactions WHERE owner = ? OR buyer = ?
                   ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?"""
            ).use { ps ->
                ps.setString(1, player.toString())
                ps.setString(2, player.toString())
                ps.setInt(3, limit)
                ps.setInt(4, offset)
                ps.executeQuery().use { rs ->
                    val out = mutableListOf<ShopTransaction>()
                    while (rs.next()) out += map(rs)
                    return out
                }
            }
        }
    }

    override fun findByOwnerOrBuyer(
        player: UUID, limit: Int, offset: Int, window: ShopHistoryWindow,
    ): List<ShopTransaction> = ds.connection.use { connection ->
        connection.prepareStatement(
            """SELECT * FROM shop_transactions WHERE (owner = ? OR buyer = ?)
               AND created_at >= ? AND created_at < ?
               ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?""",
        ).use { statement ->
            statement.setString(1, player.toString())
            statement.setString(2, player.toString())
            statement.setLong(3, window.fromMs)
            statement.setLong(4, window.toMs)
            statement.setInt(5, limit)
            statement.setInt(6, offset)
            statement.executeQuery().use { rows ->
                buildList { while (rows.next()) add(map(rows)) }
            }
        }
    }

    override fun countUnnotified(owner: UUID): Int {
        ds.connection.use { c ->
            c.prepareStatement("SELECT COUNT(*) FROM shop_transactions WHERE owner = ? AND notified = 0").use { ps ->
                ps.setString(1, owner.toString())
                ps.executeQuery().use { rs -> return if (rs.next()) rs.getInt(1) else 0 }
            }
        }
    }

    override fun markNotified(owner: UUID) {
        ds.connection.use { c ->
            c.prepareStatement("UPDATE shop_transactions SET notified = 1 WHERE owner = ? AND notified = 0").use { ps ->
                ps.setString(1, owner.toString())
                ps.executeUpdate()
            }
        }
    }

    override fun pendingSales(owner: UUID): PendingShopSales = ds.connection.use { connection ->
        connection.prepareStatement(
            "SELECT COUNT(*), COALESCE(MAX(id), 0) FROM shop_transactions WHERE owner = ? AND notified = 0"
        ).use { statement ->
            statement.setString(1, owner.toString())
            statement.executeQuery().use { rows ->
                rows.next()
                PendingShopSales(rows.getInt(1), rows.getLong(2))
            }
        }
    }

    override fun markNotifiedThrough(owner: UUID, lastId: Long) {
        ds.connection.use { connection ->
            connection.prepareStatement(
                "UPDATE shop_transactions SET notified = 1 WHERE owner = ? AND notified = 0 AND id <= ?"
            ).use { statement ->
                statement.setString(1, owner.toString())
                statement.setLong(2, lastId)
                statement.executeUpdate()
            }
        }
    }

    override fun prune(beforeMs: Long): Int {
        ds.connection.use { c ->
            c.prepareStatement("DELETE FROM shop_transactions WHERE created_at < ?").use { ps ->
                ps.setLong(1, beforeMs)
                return ps.executeUpdate()
            }
        }
    }

    @Suppress("NestedBlockDepth")
    override fun avgPriceInWindow(item: String, fromMs: Long, toMs: Long): PriceStats? {
        var result: PriceStats? = null
        ds.connection.use { c ->
            c.prepareStatement(
                """SELECT CAST(SUM(total_price) AS REAL) / SUM(quantity), COUNT(*)
                   FROM shop_transactions
                   WHERE UPPER(item) = ? AND direction = 'SELL'
                     AND created_at >= ? AND created_at < ?"""
            ).use { ps ->
                ps.setString(1, item.uppercase())
                ps.setLong(2, fromMs)
                ps.setLong(3, toMs)
                ps.executeQuery().use { rs ->
                    if (rs.next()) {
                        val avg = rs.getDouble(1)
                        val count = rs.getInt(2)
                        if (count > 0) result = PriceStats(avg, count)
                    }
                }
            }
        }
        return result
    }

    private fun map(rs: ResultSet) = ShopTransaction(
        id = rs.getLong("id"),
        shopId = rs.getLong("shop_id"),
        owner = UUID.fromString(rs.getString("owner")),
        buyer = UUID.fromString(rs.getString("buyer")),
        direction = SignDirection.valueOf(rs.getString("direction")),
        item = rs.getString("item"),
        contents = rs.getString("item_contents"),
        quantity = rs.getInt("quantity"),
        totalPrice = rs.getLong("total_price"),
        createdAt = rs.getLong("created_at"),
        notified = rs.getBoolean("notified"),
    )
}
