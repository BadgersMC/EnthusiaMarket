package net.badgersmc.em.application

import net.badgersmc.em.domain.auction.AuctionRepository
import net.badgersmc.em.domain.offer.SellOfferRepository
import net.badgersmc.em.domain.ports.GuildProvider
import net.badgersmc.em.domain.ports.MarketAcquisitionBlockedException
import net.badgersmc.em.domain.ports.MarketModerationPolicy
import net.badgersmc.em.domain.ports.MarketMutationGate
import net.badgersmc.em.domain.ports.RegionMemberSync
import net.badgersmc.em.domain.shop.ShopLocationIndex
import net.badgersmc.em.domain.shop.ShopRepository
import net.badgersmc.em.domain.shop.SignDirection
import net.badgersmc.em.domain.stall.OwnerRef
import net.badgersmc.em.domain.stall.OwnerType
import net.badgersmc.em.domain.stall.Stall
import net.badgersmc.em.domain.stall.StallId
import net.badgersmc.em.domain.stall.StallRepository
import net.badgersmc.em.domain.stall.StallState
import net.badgersmc.nexus.annotations.Service
import java.time.Instant
import java.util.UUID
import java.util.logging.Level
import java.util.logging.Logger

@Service
@Suppress("LongParameterList")
class StallConversionService(
    private val stalls: StallRepository,
    private val shops: ShopRepository,
    private val shopLocations: ShopLocationIndex,
    private val guilds: GuildProvider,
    private val limits: LimitResolutionService,
    private val ownership: StallOwnershipCounter,
    private val sellback: StallSellbackService,
    private val offers: SellOfferRepository,
    private val auctions: AuctionRepository,
    private val ipLimiter: IpLimiter,
    private val moderation: MarketModerationPolicy,
    private val gate: MarketMutationGate,
    regions: RegionMemberSync,
) {
    data class Plan(val stall: Stall, val target: OwnerRef, val guildName: String)

    sealed interface Result {
        data class Ready(val plan: Plan) : Result
        data class Converted(val plan: Plan) : Result
        data class Rejected(val reason: String) : Result
    }

    private data class Pending(val plan: Plan, val expiresAt: Instant)

    private val pending = mutableMapOf<UUID, Pending>()
    private val regionAccess = StallRegionAccessService(guilds, regions, gate)
    private val log = Logger.getLogger(StallConversionService::class.java.name)

    @Synchronized
    fun preview(id: StallId, actor: UUID): Result {
        val now = Instant.now()
        pending.entries.removeIf { !now.isBefore(it.value.expiresAt) }
        pending.remove(actor)
        return prepare(id, actor).also {
            if (it is Result.Ready) pending[actor] = Pending(it.plan, now.plusSeconds(CONFIRM_SECONDS))
        }
    }

    @Synchronized
    fun confirm(id: StallId, actor: UUID, ip: String): Result {
        val quote = pending[actor]
        if (quote == null || quote.plan.stall.id != id || !Instant.now().isBefore(quote.expiresAt)) {
            return Result.Rejected("Run /em stall convert ${id.value} for a new confirmation.")
        }
        pending.remove(actor)

        // A release or projection failure after commit must never report that the transfer did not happen.
        var committed: Result.Converted? = null
        return try {
            moderation.withAcquisitionPermit(actor) {
                val ready = prepare(id, actor)
                if (ready !is Result.Ready) return@withAcquisitionPermit ready
                if (ready.plan != quote.plan) {
                    return@withAcquisitionPermit Result.Rejected("The stall or guild changed. Request a new confirmation.")
                }
                convert(ready.plan, ip).also { if (it is Result.Converted) committed = it }
            }
        } catch (_: MarketAcquisitionBlockedException) {
            committed ?: Result.Rejected("Market acquisitions are currently restricted for your account.")
        } catch (error: Exception) {
            log.log(Level.WARNING, "Stall conversion failed for ${id.value}", error)
            committed ?: Result.Rejected("Market could not convert the stall. Please try again.")
        }
    }

    private fun prepare(id: StallId, actor: UUID): Result {
        val stall = stalls.findById(id) ?: return Result.Rejected("That stall does not exist.")
        if (stall.state != StallState.OWNED || gate.isStallLocked(id.value)) {
            return Result.Rejected("This stall must be active and available before you can convert it.")
        }
        val guild = if (stall.owner.type == OwnerType.GUILD) guilds.guildById(stall.owner.id) else guilds.guildOf(actor)
        if (guild == null || !guilds.isMember(actor, guild.id)) {
            return Result.Rejected("You must belong to the guild involved in this conversion.")
        }
        val target = destination(stall, actor, guild)
            ?: return Result.Rejected("Only the personal owner with guild shop permissions, or the owning guild's leader, can convert this stall.")
        if (offers.findByStall(id) != null || auctions.hasUnsettledAuction(id)) {
            return Result.Rejected("Resolve this stall's sale offer or auction before converting it.")
        }
        val (refund, refundablePeriods) = sellback.computeRefund(stall)
        if (refund > 0 || refundablePeriods > 0) {
            return Result.Rejected("This stall still has refundable prepaid rent. Convert it once only the current rent period remains.")
        }
        if (target.type == OwnerType.GUILD &&
            shops.findByStall(id.value).any { !it.adminShop && it.direction == SignDirection.TRADE }
        ) {
            return Result.Rejected("Guild stalls support BUY and SELL shops. A barter shop is still registered here.")
        }
        val cap = destinationLimit(stall, target, actor)
        if (cap is LimitResolutionService.ClaimDecision.Rejected) {
            return Result.Rejected("This conversion would exceed the receiving owner's stall limit.")
        }
        return Result.Ready(Plan(stall, target, guild.name))
    }

    private fun destination(stall: Stall, actor: UUID, guild: GuildProvider.GuildRef): OwnerRef? =
        when (stall.owner.type) {
            OwnerType.SOLO -> OwnerRef.guild(guild.id).takeIf {
                stall.owner == OwnerRef.solo(actor) &&
                    guilds.hasShopPermission(actor, guild.id, GuildProvider.GuildPermission.MANAGE_SHOPS)
            }
            OwnerType.GUILD -> OwnerRef.solo(actor).takeIf {
                stall.owner.id == guild.id && guilds.visualById(guild.id)?.leaderId == actor
            }
            OwnerType.NONE -> null
        }

    private fun destinationLimit(stall: Stall, target: OwnerRef, actor: UUID): LimitResolutionService.ClaimDecision {
        if (target.type == OwnerType.GUILD) {
            return limits.canClaimForGuild(actor, ownership.guildCount(target.id), guilds.extraGuildStalls(target.id))
        }
        val counts = ownership.counts(actor)
        return limits.canClaim(actor, stall.kind, counts.total, counts.byKind[stall.kind] ?: 0)
    }

    private fun convert(plan: Plan, ip: String): Result {
        val previous = plan.stall
        val reservation = ipLimiter.transferStall(ip, previous.owner.id, plan.target.id)
        if (!reservation.allowed) return Result.Rejected("There is already another stall reservation for your connection.")
        var changed = false
        var regionAttempted = false
        try {
            val updated = previous.copy(owner = plan.target, members = emptySet())
            if (updated.owner.type == OwnerType.GUILD &&
                UUID.fromString(previous.owner.id) !in guilds.memberIds(updated.owner.id)
            ) {
                return Result.Rejected("Market could not verify the guild roster.")
            }
            regionAttempted = true
            if (!regionAccess.sync(updated)) return Result.Rejected("The stall's region is currently unavailable.")
            changed = stalls.convertOwnership(previous, plan.target)
            if (!changed) return Result.Rejected("The stall changed before conversion. Request a new confirmation.")
        } finally {
            if (!changed) {
                ipLimiter.rollback(reservation.reservation)
                if (regionAttempted) restoreRegion(previous)
            }
        }
        refreshProjections(previous)
        return Result.Converted(plan)
    }

    private fun restoreRegion(previous: Stall) {
        runCatching {
            val current = stalls.findById(previous.id) ?: return
            regionAccess.sync(current)
        }.onFailure { log.log(Level.WARNING, "Could not restore region access for ${previous.id.value}", it) }
    }

    private fun refreshProjections(previous: Stall) {
        val id = previous.id
        runCatching {
            // Connections belonging to the former owner are free once that owner has no stall left.
            if (stalls.all().none { it.owner == previous.owner }) ipLimiter.releaseStallByOwnerId(previous.owner.id)
        }.onFailure { log.log(Level.WARNING, "Could not refresh connection reservations for ${id.value}", it) }
        runCatching { shops.findByStall(id.value).forEach(shopLocations::put) }
            .onFailure { log.log(Level.WARNING, "Could not refresh shop access for ${id.value}", it) }
        runCatching { stalls.onExternalStateCommit(id) }
            .onFailure { log.log(Level.WARNING, "Could not refresh stall access for ${id.value}", it) }
    }

    companion object {
        const val CONFIRM_SECONDS = 30L
    }
}