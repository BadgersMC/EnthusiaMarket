package net.badgersmc.em.infrastructure.persistence

import net.badgersmc.em.domain.stall.OwnerRef
import net.badgersmc.em.domain.stall.OwnerType
import net.badgersmc.em.domain.stall.Stall
import net.badgersmc.em.domain.stall.StallConversionRecord
import net.badgersmc.em.domain.stall.StallId
import java.sql.Connection
import java.time.Instant

internal object StallConversionSql {
    fun find(conn: Connection, id: StallId): StallConversionRecord? =
        conn.prepareStatement("SELECT * FROM stall_conversions WHERE stall_id = ?").use { ps ->
            ps.setString(1, id.value)
            ps.executeQuery().use { rows ->
                if (!rows.next()) return null
                StallConversionRecord(
                    Instant.ofEpochMilli(rows.getLong("available_at")),
                    rows.getLong("tenancy_started").takeUnless { it == -1L }?.let(Instant::ofEpochMilli),
                    OwnerRef(OwnerType.valueOf(rows.getString("original_owner_type")), rows.getString("original_owner_id")),
                )
            }
        }

    // Called only after the guarded stall UPDATE has locked the row for this transaction.
    fun record(conn: Connection, stall: Stall, at: Instant) {
        val originalOwner = find(conn, stall.id)?.takeIf { it.ownerSince == stall.ownerSince }?.originalOwner ?: stall.owner
        conn.prepareStatement("DELETE FROM stall_conversions WHERE stall_id = ?").use { ps ->
            ps.setString(1, stall.id.value)
            ps.executeUpdate()
        }
        conn.prepareStatement(
            """INSERT INTO stall_conversions (stall_id, available_at, tenancy_started, original_owner_type, original_owner_id)
               VALUES (?, ?, ?, ?, ?)""",
        ).use { ps ->
            ps.setString(1, stall.id.value)
            ps.setLong(2, at.plus(StallConversionRecord.COOLDOWN).toEpochMilli())
            ps.setLong(3, stall.ownerSince?.toEpochMilli() ?: -1)
            ps.setString(4, originalOwner.type.name)
            ps.setString(5, originalOwner.id)
            check(ps.executeUpdate() == 1)
        }
    }

    fun claimSellback(conn: Connection, stall: Stall): Boolean = conn.prepareStatement(
        """UPDATE stalls SET moderation_revision = moderation_revision + 1
           WHERE id = ? AND state = ? AND owner_type = ? AND owner_id = ? AND moderation_revision = ?
             AND COALESCE(owner_since, -1) = ? AND COALESCE(next_rent_at, -1) = ?
             AND NOT EXISTS (SELECT 1 FROM market_moderation_locks WHERE stall_id = ?)""",
    ).use { ps ->
        ps.setString(1, stall.id.value)
        ps.setString(2, stall.state.name)
        ps.setString(3, stall.owner.type.name)
        ps.setString(4, stall.owner.id)
        ps.setLong(5, stall.moderationRevision)
        ps.setLong(6, stall.ownerSince?.toEpochMilli() ?: -1)
        ps.setLong(7, stall.nextRentAt?.toEpochMilli() ?: -1)
        ps.setString(8, stall.id.value)
        ps.executeUpdate() == 1
    }
}
