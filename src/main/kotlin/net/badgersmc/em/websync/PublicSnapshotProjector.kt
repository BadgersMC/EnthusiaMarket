package net.badgersmc.em.websync

import net.badgersmc.em.application.ItemStackSerializer
import net.badgersmc.em.application.RentTimingPolicy
import net.badgersmc.em.config.EnthusiaMarketConfig
import net.badgersmc.em.domain.ports.GuildProvider
import net.badgersmc.em.domain.ports.RegionProvider
import net.badgersmc.em.domain.shop.ShopRepository
import net.badgersmc.em.domain.stall.StallId
import net.badgersmc.em.domain.stall.StallRepository
import net.badgersmc.em.domain.stall.StallState
import org.bukkit.Bukkit
import java.util.UUID

class PublicSnapshotProjector(
    private val stalls: StallRepository,
    private val shops: ShopRepository,
    private val regions: RegionProvider,
    private val guilds: GuildProvider,
    private val availability: ShopAvailabilityCalculator,
    private val canonical: CanonicalMarketMap,
    private val config: EnthusiaMarketConfig,
    private val items: PublicItemSerializer = PublicItemSerializer(),
    avatars: PublicOwnerAvatarResolver = PublicOwnerAvatarResolver(),
    ownerProjection: PublicOwnerProjection? = null,
) {
    internal val names = websiteNames()
    private val ownerProjection = ownerProjection ?: PublicOwnerProjection(guilds, avatars, names::peek)

    internal fun ready(id: String, submit: (() -> Unit) -> Boolean, main: (() -> Unit) -> Unit): Boolean {
        val stall = stalls.findById(StallId(id)) ?: return true
        val ids = buildSet {
            if (stall.owner.type == net.badgersmc.em.domain.stall.OwnerType.SOLO) {
                runCatching { UUID.fromString(stall.owner.id) }.getOrNull()?.let(::add)
            }
            addAll(stall.members)
            shops.findByStall(id).forEach { add(it.owner) }
        }
        return names.ready(ids, submit, main)
    }

    data class ValidationResult(val errors: List<String>, val diagnostics: List<String>)
    data class Diagnostics(
        var unresolvedOwners: Int = 0,
        var unresolvedMembers: Int = 0,
        var malformedShops: Int = 0,
        var unavailableBuyContainers: Int = 0,
    )

    @Suppress("LongMethod", "CyclomaticComplexMethod")
    fun capture(stallId: String, diagnostics: Diagnostics = Diagnostics()): PublicStall {
        check(Bukkit.isPrimaryThread()) { "Public snapshots must be captured on the Bukkit main thread" }
        val mapping = canonical.stalls[stallId] ?: error("missing_canonical_mapping")
        val stall = stalls.findById(StallId(stallId)) ?: error("missing_persisted_stall")
        if (stall.regionId != stallId) error("noncanonical_region_identity")
        val bounds = regions.bounds(stall.world, stall.regionId) ?: error("missing_region")
        if (bounds.minX > bounds.maxX || bounds.minY > bounds.maxY || bounds.minZ > bounds.maxZ) error("invalid_bounds")
        fun center(minimum: Int, maximum: Int): Int {
            val value = Math.floorDiv(minimum.toLong() + maximum.toLong(), 2L)
            if (value !in -30_000_000L..30_000_000L) error("invalid_bounds")
            return value.toInt()
        }
        val center = PublicLocation(
            stall.world,
            center(bounds.minX, bounds.maxX),
            center(bounds.minY, bounds.maxY),
            center(bounds.minZ, bounds.maxZ),
        )
        val persistedShops = shops.findByStall(stallId)
        if (persistedShops.size > 256) error("shop_count_limit")
        val publicShops = persistedShops.sortedBy { it.id }.mapNotNull { shop ->
            if (shop.id <= 0 || shop.id > Int.MAX_VALUE) { diagnostics.malformedShops++; return@mapNotNull null }
            runCatching {
                val sell = ItemStackSerializer.deserialize(shop.sellItem) ?: error("sell_item")
                val cost = ItemStackSerializer.deserialize(shop.costItem) ?: error("cost_item")
                val resolvedShopName = names.peek(shop.owner)
                if (resolvedShopName == null) diagnostics.unresolvedOwners++
                val shopName = PublicNameResolver.player(shop.owner) { resolvedShopName }
                val available = availability.availableTrades(shop, stall)
                if (shop.direction.name == "BUY" && available == 0) diagnostics.unavailableBuyContainers++
                PublicShop(
                    id = shop.id,
                    owner = PublicIdentity(shop.owner.toString(), shopName.take(64)),
                    direction = shop.direction.name,
                    sellItem = items.serialize(sell),
                    sellAmount = shop.sellAmount,
                    costItem = items.serialize(cost),
                    costAmount = shop.costAmount,
                    interaction = PublicInteraction(shop.signWorld, shop.signX, shop.signY, shop.signZ, "SHOP_SIGN"),
                    stockCount = shop.stockCount,
                    availableTrades = available,
                    searchable = shop.searchEnabled,
                )
            }.getOrElse { diagnostics.malformedShops++; null }
        }
        if (stall.members.size > 256) error("member_count_limit")
        val members = stall.members.mapNotNull { member ->
            PublicNameResolver.delegatedMember(member, names::peek)
                ?.take(64) ?: run { diagnostics.unresolvedMembers++; null }
        }.distinct().sorted().take(256)
        val projectedOwner = ownerProjection.project(stall.owner)
        if (projectedOwner.unresolved) diagnostics.unresolvedOwners++
        val owner = projectedOwner.owner
        val effectiveNextRentAt = RentTimingPolicy.effectiveNextRentAt(stall, config)
        val rentTimingStatus = when {
            stall.state != StallState.OWNED && stall.state != StallState.GRACE -> "NOT_APPLICABLE"
            stall.nextRentAt != null -> "PERSISTED"
            effectiveNextRentAt != null -> "LEGACY_DERIVED"
            else -> "UNAVAILABLE"
        }
        return PublicStall(
            id = stallId,
            buildingId = mapping.buildingId,
            floor = mapping.floor,
            location = center,
            owner = owner,
            stallState = stall.state.name,
            ownerSince = stall.ownerSince?.toString(),
            nextRentAt = effectiveNextRentAt?.toString(),
            graceEndsAt = RentTimingPolicy.graceEndsAt(stall, config)?.toString(),
            rentTimingStatus = rentTimingStatus,
            members = members,
            shops = publicShops,
        )
    }

    fun validateLive(): List<String> = validateLiveReport().errors

    @Suppress("CyclomaticComplexMethod")
    fun validateLiveReport(): ValidationResult {
        val errors = canonical.validate().toMutableList()
        val expected = canonical.stallIds.toSet()
        val persisted = stalls.all().map { it.id.value }.toSet()
        if (persisted != expected) errors += "persisted_stall_ids"
        for (id in canonical.stallIds) {
            val stall = stalls.findById(StallId(id))
            if (stall == null) { errors += "missing_stall:$id"; continue }
            if (stall.regionId != id || !regions.exists(stall.world, id)) errors += "missing_region:$id"
            val bounds = regions.bounds(stall.world, id)
            if (bounds == null || invalid(bounds)) {
                errors += "invalid_bounds:$id"
            } else if (!validCenter(bounds)) {
                errors += "invalid_center:$id"
            }
        }
        return ValidationResult(errors, emptyList())
    }

    private fun invalid(bounds: RegionProvider.RegionBounds): Boolean =
        bounds.minX > bounds.maxX || bounds.minY > bounds.maxY || bounds.minZ > bounds.maxZ

    private fun validCenter(bounds: RegionProvider.RegionBounds): Boolean = listOf(
        Math.floorDiv(bounds.minX.toLong() + bounds.maxX.toLong(), 2L),
        Math.floorDiv(bounds.minY.toLong() + bounds.maxY.toLong(), 2L),
        Math.floorDiv(bounds.minZ.toLong() + bounds.maxZ.toLong(), 2L),
    ).all { it in -30_000_000L..30_000_000L }
}
