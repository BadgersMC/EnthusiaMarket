package net.badgersmc.em.application

import net.badgersmc.em.config.EnthusiaMarketConfig
import net.badgersmc.em.domain.offer.SellOfferRepository
import net.badgersmc.em.domain.ports.EconomyProvider
import net.badgersmc.em.domain.ports.GuildProvider
import net.badgersmc.em.domain.ports.MarketMutationGate
import net.badgersmc.em.domain.ports.RegionMemberSync
import net.badgersmc.em.domain.ports.SchematicService
import net.badgersmc.em.domain.shop.ShopRepository
import net.badgersmc.em.domain.stall.OwnerRef
import net.badgersmc.em.domain.stall.OwnerType
import net.badgersmc.em.domain.stall.Stall
import net.badgersmc.em.domain.stall.StallConversionRecord
import net.badgersmc.em.domain.stall.StallId
import net.badgersmc.em.domain.stall.StallRepository
import net.badgersmc.em.domain.stall.StallState
import net.badgersmc.em.events.StallStateChangedEvent
import net.badgersmc.nexus.annotations.Service
import org.bukkit.Bukkit
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.logging.Logger
import kotlin.math.ceil

/**
 * Voluntary relinquish flow: owner runs `/em sellback <stall>` and
 * gets back the stall's UNOWNED state plus a refund of prepaid rent
 * minus the current period (today is non-refundable). Only non-admin
 * shops are removed; administrative shops remain.
 *
 * Schematic restoration is best-effort after a completed sellback.
 * Moderation reservations block confirmation before any state or payment changes.
 *
 * Two-step protocol used by the command layer:
 * 1. [quote] — pure read, returns refund + shop count for the
 *    confirmation prompt.
 * 2. [execute] — does the refund / state reset / wipe atomically
 *    from the caller's perspective; failures rollback the refund
 *    when possible.
 */
@Service
class StallSellbackService(
    private val stalls: StallRepository,
    private val shops: ShopRepository,
    private val offers: SellOfferRepository,
    private val economy: EconomyProvider,
    private val guildProvider: GuildProvider,
    private val config: EnthusiaMarketConfig,
    private val regionMembers: RegionMemberSync,
    private val schematics: SchematicService = SchematicService.Disabled,
    private val ipLimiter: IpLimiter,
    private val mutationGate: MarketMutationGate = MarketMutationGate.Open,
) {

    private val log = Logger.getLogger(StallSellbackService::class.java.name)

    data class Quote(
        val stall: Stall,
        val refund: Long,
        val shopCount: Int,
        /** Number of prepaid periods being refunded — for UX clarity. */
        val refundedPeriods: Int,
        val refundsOriginalPayers: Boolean = false,
    )

    sealed interface QuoteResult {
        data class Ok(val quote: Quote) : QuoteResult
        data object NotFound : QuoteResult
        data object NotAuthorised : QuoteResult
        data object NotOwned : QuoteResult
    }

    sealed interface ExecuteResult {
        data class Sold(val refund: Long, val shopsWiped: Int, val refundQueued: Boolean = false) : ExecuteResult
        data object NotFound : ExecuteResult
        data object NotAuthorised : ExecuteResult
        data object NotOwned : ExecuteResult
        data class Rejected(val reason: String) : ExecuteResult
    }

    fun quote(stallId: StallId, actor: UUID): QuoteResult {
        val stall = stalls.findById(stallId) ?: return QuoteResult.NotFound
        if (stall.state !in OWNERSHIP_STATES) return QuoteResult.NotOwned
        if (!stall.canManage(actor, guildProvider)) return QuoteResult.NotAuthorised

        val converted = convertedTenancy(stall)
        val (refund, periods) = if (converted == null) computeRefund(stall) else {
            val payments = originalPayerRefunds(stall, converted)
            payments.first.values.sum() to payments.second
        }
        val shopCount = shopsToRemove(stallId).size
        return QuoteResult.Ok(Quote(stall, refund, shopCount, periods, converted != null && refund > 0))
    }

    @Suppress("LongMethod", "CyclomaticComplexMethod")
    fun execute(stallId: StallId, actor: UUID): ExecuteResult {
        val stall = stalls.findById(stallId) ?: return ExecuteResult.NotFound
        if (stall.state !in OWNERSHIP_STATES) return ExecuteResult.NotOwned
        if (!stall.canManage(actor, guildProvider)) return ExecuteResult.NotAuthorised
        if (mutationGate.isStallLocked(stallId.value)) {
            return ExecuteResult.Rejected("This stall is temporarily unavailable")
        }

        val converted = convertedTenancy(stall)
        val refunds = converted?.let { originalPayerRefunds(stall, it).first }
        val refund = refunds?.values?.sum() ?: computeRefund(stall).first
        val previousShops = shopsToRemove(stallId)

        // Reset stall to UNOWNED FIRST — ownership durable before money moves.
        val previousState = stall.state
        try {
            if (refunds != null) {
                if (!stalls.sellbackWithRefunds(stall, refunds)) {
                    return ExecuteResult.Rejected("The stall changed. Request a new sellback quote.")
                }
            } else {
                resetStall(stall, refund)
            }

        } catch (e: Exception) {
            return ExecuteResult.Rejected("Stall reset failed; contact an admin")
        }

        // Pay refund. If deposit fails, rollback stall to previous state.
        val paid = refunds != null || refund == 0L || runCatching {
            if (stall.owner.type == OwnerType.GUILD) guildProvider.bankDeposit(stall.owner.id, refund)
            else economy.deposit(UUID.fromString(stall.owner.id), refund)
        }.getOrDefault(false)
        if (!paid) {
            try {
                stalls.save(stall.copy(
                    state = previousState,
                    owner = stall.owner,
                    ownerSince = stall.ownerSince,
                    winningBid = stall.winningBid,
                    members = stall.members,
                    nextRentAt = stall.nextRentAt,
                ))
            } catch (_: Exception) { }
            return ExecuteResult.Rejected("Failed to deposit refund of $refund to your account")
        }

        if (refunds != null) runCatching { stalls.onExternalStateCommit(stall.id) }
            .onFailure { log.warning("Sellback projection refresh failed for ${stallId.value}: ${it.message}") }
        if (refunds == null && refund > 0) runCatching { stalls.finishSellbackAccess(stall) }
            .onFailure { log.warning("Sellback access cleanup failed for ${stallId.value}: ${it.message}") }

        runCatching { ipLimiter.releaseStallByOwnerId(stall.owner.id) }
            .onFailure { log.warning("Sellback IP projection cleanup failed: ${it.message}") }
        // M3 — drop any lingering sell offer on the now-UNOWNED
        // stall so a follow-up click doesn't trip the
        // offer-mutex check (matches StallBuyoutService cleanup
        // pattern: best-effort, logged, never re-thrown).
        if (runCatching { offers.findByStall(stallId) }.getOrNull() != null) {
            try {
                offers.delete(stallId)
            } catch (cleanupErr: Exception) {
                log.warning(
                    "StallSellbackService.execute: failed to cleanup lingering sell offer for " +
                        "${stallId.value}. cause=${cleanupErr.message}"
                )
            }
        }

        // Remove listings from the previous tenancy.
        var wiped = 0
        for (shop in previousShops) {
            try {
                shops.delete(shop.id)
                wiped++
            } catch (e: Exception) {
                log.warning(
                    "StallSellbackService.execute: failed to delete shop ${shop.id} " +
                        "bound to stall ${stallId.value}; continuing. cause=${e.message}"
                )
            }
        }

        // Strip WG owner + member rights from the released region so
        // the previous owner can no longer build inside a stall they
        // no longer own. The next buyer's StallBuyoutService.buy call
        // will re-set the owner.
        try {
            regionMembers.clearOwnersAndMembers(stall.world, stall.regionId)
        } catch (e: Exception) {
            log.warning(
                "StallSellbackService: WG owner/member clear failed for stall " +
                    "${stallId.value}. The DB owner is UNOWNED but WG perms may need a " +
                    "manual /rg removeowner. cause=${e.message}"
            )
        }

        fireStateChanged(stallId.value, previousState, StallState.UNOWNED)

        // REQ-271 — revert the geometry to the pre-claim snapshot now the
        // stall is UNOWNED. Best-effort: a failed restore must not roll back
        // the completed sellback (REQ-272/273). Gated on schematics.enabled.
        if (config.schematics.enabled) {
            val restore = schematics.restore(stall.id.value, stall.world, stall.regionId)
            if (restore is SchematicService.Result.Failure) {
                log.warning(
                    "StallSellbackService.execute: schematic restore failed for stall " +
                        "${stallId.value}; geometry left as-is. cause=${restore.cause.message}"
                )
            }
        }

        return ExecuteResult.Sold(refund, wiped, refunds != null && refund > 0)
    }

    private fun shopsToRemove(stallId: StallId) =
        shops.findByStall(stallId.value).filterNot { it.adminShop }

    private fun resetStall(stall: Stall, refund: Long) {
        val cleared = stall.copy(
            state = StallState.UNOWNED, owner = OwnerRef.unowned(), ownerSince = null,
            winningBid = 0, members = emptySet(), nextRentAt = null,
        )
        if (refund > 0) stalls.savePendingSellback(cleared) else stalls.save(cleared)
    }

    private fun convertedTenancy(stall: Stall) =
        stalls.conversionRecord(stall.id)?.takeIf { it.ownerSince == stall.ownerSince }

    private fun originalPayerRefunds(
        stall: Stall, conversion: StallConversionRecord,
        now: Instant = Instant.now(),
    ): Pair<Map<OwnerRef, Long>, Int> {
        val periods = refundablePeriods(stall, now)
        if (periods == 0) return emptyMap<OwnerRef, Long>() to 0
        val receipts = stalls.futureRentReceipts(stall, now).take(periods)
        val refunds = receipts.groupingBy { it.payer }.fold(0L) { total, receipt -> total + receipt.amount }.toMutableMap()
        // Legacy prepayments have no dated receipts. Preserve the first owner's existing refund entitlement.
        val estimated = (periods - receipts.size) * stall.rentPerDay
        if (estimated > 0) refunds.merge(conversion.originalOwner, estimated, Long::plus)
        return refunds to periods
    }

    /**
     * Refund = whole periods of prepayment beyond the current one,
     * valued from receipts for this tenancy. Periods without receipts use
     * the recorded renewal rate.
     *
     * The "current" period (today) is non-refundable — owner already
     * had the use of it. A stall with `nextRentAt <= now` has no
     * prepayment to refund.
     */
    internal fun computeRefund(stall: Stall): Pair<Long, Int> {
        val now = Instant.now()
        val refundable = refundablePeriods(stall, now)
        if (refundable == 0) return 0L to 0
        val payments = stalls.futureRentPayments(stall, now).take(refundable)
        val refund = payments.sum() + (refundable - payments.size) * stall.rentPerDay
        return refund to refundable
    }

    private fun refundablePeriods(stall: Stall, now: Instant): Int {
        val nextRent = stall.nextRentAt ?: return 0
        val remaining = Duration.between(now, nextRent)
        if (remaining.isZero || remaining.isNegative) return 0

        val interval = collectionInterval()
        if (interval.seconds <= 0L) return 0

        // Whole periods of prepayment (current period inclusive), then
        // subtract one for the non-refundable current period.
        // Use ceiling division to correctly count partial periods.
        val periodsTotal = ceil(remaining.seconds.toDouble() / interval.seconds).toInt()
        return (periodsTotal - 1).coerceAtLeast(0)
    }

    private fun collectionInterval(): Duration = try {
        Duration.parse(config.rent.collectionInterval)
    } catch (_: java.time.format.DateTimeParseException) {
        Duration.ofDays(1)
    }

    private fun fireStateChanged(stallId: String, previous: StallState, current: StallState) {
        if (previous == current) return
        try {
            Bukkit.getServer()?.pluginManager?.callEvent(
                StallStateChangedEvent(stallId, previous, current)
            )
        } catch (e: Exception) {
            log.warning("Failed to fire StallStateChangedEvent for $stallId: ${e.message}")
        }
    }

    private companion object {
        val OWNERSHIP_STATES = setOf(StallState.OWNED, StallState.GRACE)
    }
}
