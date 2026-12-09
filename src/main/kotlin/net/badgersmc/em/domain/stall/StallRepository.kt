package net.badgersmc.em.domain.stall

import java.time.Instant
import java.time.Duration

data class RentPayment(
    val payer: OwnerRef,
    val amount: Long,
    val paidAt: Instant,
    val coveredFrom: Instant,
)

data class StallConversionRecord(val availableAt: Instant, val ownerSince: Instant?, val originalOwner: OwnerRef) {
    companion object {
        val COOLDOWN: Duration = Duration.ofHours(24)
    }
}

interface StallRepository {
    enum class DeleteResult { DELETED, NOT_FOUND, NOT_UNOWNED, REFERENCED }
    fun findById(id: StallId): Stall?
    fun findByIds(ids: Collection<StallId>): Map<StallId, Stall> =
        ids.mapNotNull { id -> findById(id)?.let { id to it } }.toMap()
    fun findByRegion(world: String, regionId: String): Stall?
    fun all(): List<Stall>
    fun byState(state: StallState): List<Stall>
    fun save(stall: Stall)
    /** A failed refund may reinstate the exact same tenancy. */
    fun savePendingSellback(stall: Stall) = save(stall)
    fun finishSellbackAccess(previous: Stall) = Unit
    fun savePaidExtension(stall: Stall, payment: RentPayment)
    /** Paid future periods for this tenancy, most recent coverage first. */
    fun futureRentPayments(stall: Stall, now: Instant): List<Long> = emptyList()
    fun futureRentReceipts(stall: Stall, now: Instant): List<RentPayment> = emptyList()
    fun conversionRecord(id: StallId): StallConversionRecord? = null
    /** Release the exact tenancy and durably schedule each recipient's refund together. */
    fun sellbackWithRefunds(previous: Stall, refunds: Map<OwnerRef, Long>): Boolean = false
    /** Persist the guild award and consume its opening-round win in one transaction. */
    fun saveOpeningRoundGuildAward(stall: Stall, roundId: String)
    /** Convert a current tenancy and its shop access in one transaction. */
    fun convertOwnership(expected: Stall, target: OwnerRef, at: Instant = Instant.now()): Boolean = false
    /** Notify projections after another repository commits a stall state change. */
    fun onExternalStateCommit(id: StallId) = Unit
    fun create(stall: Stall)
    /** Remove a vacant stall only when no persisted records still reference it. */
    fun deleteIfUnowned(id: StallId): DeleteResult = DeleteResult.REFERENCED
}
