package net.badgersmc.em.infrastructure.listeners

import com.sk89q.worldedit.bukkit.BukkitAdapter
import com.sk89q.worldedit.math.BlockVector2
import com.sk89q.worldedit.math.BlockVector3
import com.sk89q.worldguard.WorldGuard
import com.sk89q.worldguard.domains.DefaultDomain
import com.sk89q.worldguard.protection.flags.Flags
import com.sk89q.worldguard.protection.flags.RegionGroup
import com.sk89q.worldguard.protection.flags.StateFlag
import com.sk89q.worldguard.protection.managers.RegionManager
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion
import com.sk89q.worldguard.protection.regions.ProtectedPolygonalRegion
import com.sk89q.worldguard.protection.regions.ProtectedRegion
import net.badgersmc.em.config.EnthusiaMarketConfig
import net.badgersmc.em.domain.ports.RegionProvisioner
import net.badgersmc.em.domain.stall.StallRepository
import net.badgersmc.em.infrastructure.worldguard.StallRegionComponentId
import net.badgersmc.em.infrastructure.worldguard.applyStallInteractionDefaults
import org.bukkit.Bukkit

/** Builds a WorldGuard stall root and disjoint cuboids for its usable interior and marked floor. */
internal class StallRegionWorldGuardWriter(
    private val config: EnthusiaMarketConfig,
    private val provisioner: RegionProvisioner,
) {
    fun validate(draft: StallRegionDraft): String? {
        return if (draft.floorOnly) validateFloor(draft) else validateDraft(draft) ?: validateAirBoundary(draft)
    }

    private fun validateFloor(draft: StallRegionDraft): String? {
        if (!StallRegionDraftValidation.validDraftPolygon(draft)) return "stall_region.need_polygon"
        if (!withinAreaLimit(draft) || draft.layers.sumOf(::area) > MAX_AREA) return "stall_region.area_limit"
        val world = Bukkit.getWorld(draft.world) ?: return "stall_region.world_missing"
        val manager = manager(draft) ?: return "stall_region.manager_missing"
        val parent = manager.getRegion(config.market.parentRegion) ?: return "stall_region.parent_missing"
        val root = manager.getRegion(draft.id) ?: return "stall_region.floor_region_missing"
        if (root.priority == Int.MAX_VALUE) return "stall_region.priority_limit"
        if (draft.layers.any { requireNotNull(it.floorY) !in world.minHeight until world.maxHeight - 1 }) {
            return "stall_region.bad_height"
        }

        val regions = manager.regions.values
        val interior = regions.filter { it.id.startsWith(draft.id + StallRegionComponentId.AIR) }
            .ifEmpty { listOf(root) }
        val previous = regions.filter { StallRegionComponentId.isFloor(it.id, draft.id) }
        val outlines = draft.layers.associateWith { layer ->
            createFootprint(draft.id, layer, requireNotNull(layer.floorY) + 1)
                ?: return "stall_region.invalid_polygon"
        }
        val tiles = StallAirVolumeScanner.editableFloor(draft.layers, contains = { layer, x, z ->
            outlines.getValue(layer).contains(BlockVector3.at(x, requireNotNull(layer.floorY) + 1, z))
        }) { x, y, z ->
            val tile = BlockVector3.at(x, y, z)
            isEditableFloorTile(tile, interior, previous) { world.getBlockAt(x, y, z).type.isSolid }
        }
        val occupied = tiles.toHashSet()
        if (tiles.any { it.copy(y = it.y + 1) in occupied }) return "stall_region.floor_adjacent"
        val boxes = tiles.groupBy(StallAirBlock::y).values.flatMap(StallAirVolumeGeometry::cuboids)
        return when {
            boxes.isEmpty() -> "stall_region.floor_no_tiles"
            boxes.size > MAX_CUBOIDS -> "stall_region.shape_limit"
            !allBoxesInsideParent(boxes, parent) -> "stall_region.outside_parent"
            overlapsAnotherStall(draft, boxes, manager) -> "stall_region.overlap"
            else -> {
                draft.floorVolume = boxes
                null
            }
        }
    }

    private fun validateAirBoundary(draft: StallRegionDraft): String? {
        val manager = manager(draft) ?: return managerError(draft)
        val parent = manager.getRegion(config.market.parentRegion) ?: return "stall_region.parent_missing"
        val footprints = draft.layers.map { layer -> createFootprint(draft.id, layer, requireNotNull(draft.topY)) }
        if (footprints.any { it == null }) return "stall_region.invalid_polygon"
        if (!withinScanLimit(draft)) return "stall_region.volume_limit"
        return validateVolumes(draft, footprints.filterNotNull(), parent, manager)
    }

    private fun validateVolumes(
        draft: StallRegionDraft,
        footprints: List<ProtectedPolygonalRegion>,
        parent: ProtectedRegion,
        manager: RegionManager,
    ): String? {
        val world = Bukkit.getWorld(draft.world) ?: return "stall_region.world_missing"
        val polygons = draft.layers.zip(footprints).toMap()
        val contains: (StallRegionLayer, Int, Int) -> Boolean = { layer, x, z ->
            polygons.getValue(layer).contains(BlockVector3.at(x, requireNotNull(layer.floorY) + 1, z))
        }
        val scannedBlocks = StallAirVolumeScanner.scan(
            draft.layers, requireNotNull(draft.topY), MAX_BLOCKS, contains,
            isAir = { x, y, z -> world.getBlockAt(x, y, z).type.isAir },
        )
        if (scannedBlocks.isEmpty()) return "stall_region.no_air"
        if (scannedBlocks.size > MAX_BLOCKS) return "stall_region.volume_limit"
        val trim = StallRegionOverlap.trimOverlaps(
            draft.id, config.market.regionPrefix, config.market.parentRegion, scannedBlocks, manager.regions.values,
        )
        if (trim.blocks.isEmpty()) return "stall_region.all_overlapping"
        val boxes = StallAirVolumeGeometry.cuboids(trim.blocks)
        return when {
            boxes.size > MAX_CUBOIDS -> "stall_region.shape_limit"
            !allBoxesInsideParent(boxes, parent) -> "stall_region.outside_parent"
            overlapsAnotherStall(draft, boxes, manager) -> "stall_region.overlap"
            else -> {
                draft.airVolume = boxes
                draft.overlapTrimmedBlocks = trim.removedBlocks
                null
            }
        }
    }

    private fun overlapsAnotherStall(draft: StallRegionDraft, boxes: List<StallRegionBox>, manager: RegionManager): Boolean {
        return StallRegionOverlap.overlaps(
            draft.id, config.market.regionPrefix, config.market.parentRegion, boxes, manager.regions.values,
        )
    }

    fun auditOverlaps(): Pair<String, StallRegionOverlap.AuditReport?> {
        val world = Bukkit.getWorld(config.market.world) ?: return "stall_region.world_missing" to null
        val manager = WorldGuard.getInstance().platform.regionContainer.get(BukkitAdapter.adapt(world))
            ?: return "stall_region.manager_missing" to null
        return "" to StallRegionOverlap.audit(config.market.regionPrefix, config.market.parentRegion, manager.regions.values)
    }

    /** Remove only a canonical stall root and its exact air-piece children. */
    fun delete(id: String, deleteMarketRecord: () -> StallRepository.DeleteResult): String {
        val world = Bukkit.getWorld(config.market.world) ?: return "stall_region.world_missing"
        val manager = WorldGuard.getInstance().platform.regionContainer.get(BukkitAdapter.adapt(world))
            ?: return "stall_region.manager_missing"
        val exactChildren = manager.regions.values.filter { StallRegionComponentId.isChild(it.id, id) }
        val previous = listOfNotNull(manager.getRegion(id)) + exactChildren
        previous.forEach { manager.removeRegion(it.id) }
        try {
            manager.save()
        } catch (_: Exception) {
            previous.forEach(manager::addRegion)
            return if (runCatching { manager.save() }.isSuccess) "stall_region.delete_failed"
            else "stall_region.delete_restore_failed"
        }
        val outcome = try { deleteMarketRecord() } catch (_: Exception) { StallRepository.DeleteResult.REFERENCED }
        if (outcome != StallRepository.DeleteResult.DELETED) {
            previous.forEach(manager::addRegion)
            if (runCatching { manager.save() }.isFailure) return "stall_region.delete_restore_failed"
        }
        return when (outcome) {
            StallRepository.DeleteResult.DELETED -> "stall_region.deleted"
            StallRepository.DeleteResult.NOT_FOUND -> "stall_region.market_missing"
            StallRepository.DeleteResult.NOT_UNOWNED -> "stall_region.not_unowned"
            StallRepository.DeleteResult.REFERENCED -> "stall_region.in_use"
        }
    }

    private fun validateDraft(draft: StallRegionDraft): String? {
        if (draft.layers.isEmpty() || draft.layers.any { !StallRegionDraftValidation.validLayer(it) }) return "stall_region.need_polygon"
        if (!withinAreaLimit(draft)) return "stall_region.area_limit"
        val world = Bukkit.getWorld(draft.world) ?: return "stall_region.world_missing"
        if (draft.layers.any { it.floorY == null }) return "stall_region.mark_floor_first"
        val top = draft.topY ?: return "stall_region.height_required"
        if (config.market.stallPriority == Int.MAX_VALUE) return "stall_region.priority_limit"
        return if (draft.layers.any { top <= requireNotNull(it.floorY) || requireNotNull(it.floorY) < world.minHeight } || top >= world.maxHeight) "stall_region.bad_height" else null
    }

    private fun withinAreaLimit(draft: StallRegionDraft): Boolean {
        return draft.layers.all { area(it) <= MAX_AREA }
    }

    private fun area(layer: StallRegionLayer): Long {
        val width = layer.points.maxOf(StallRegionPoint::x).toLong() - layer.points.minOf(StallRegionPoint::x) + 1
        val depth = layer.points.maxOf(StallRegionPoint::z).toLong() - layer.points.minOf(StallRegionPoint::z) + 1
        return width * depth
    }

    private fun withinScanLimit(draft: StallRegionDraft): Boolean {
        val top = requireNotNull(draft.topY).toLong()
        val estimated = draft.layers.sumOf { layer ->
            val width = layer.points.maxOf(StallRegionPoint::x).toLong() - layer.points.minOf(StallRegionPoint::x) + 1
            val depth = layer.points.maxOf(StallRegionPoint::z).toLong() - layer.points.minOf(StallRegionPoint::z) + 1
            width * depth * (top - requireNotNull(layer.floorY))
        }
        return estimated <= MAX_BLOCKS
    }

    private fun allBoxesInsideParent(boxes: List<StallRegionBox>, parent: ProtectedRegion): Boolean =
        boxes.all { box ->
            (box.minX..box.maxX).all { x -> (box.minY..box.maxY).all { y ->
                (box.minZ..box.maxZ).all { z -> parent.contains(BlockVector3.at(x, y, z)) }
            } }
        }

    fun save(draft: StallRegionDraft): String {
        if (draft.floorOnly) return saveFloor(draft)
        val planResult = createSavePlan(draft)
        planResult.error?.let { return it }
        val plan = planResult.plan ?: return "stall_region.save_failed"
        try {
            persist(plan, draft)
            return "stall_region.saved"
        } catch (_: Exception) {
            rollback(plan)
            return "stall_region.save_failed"
        }
    }

    private fun saveFloor(draft: StallRegionDraft): String {
        val manager = manager(draft) ?: return managerError(draft)
        val parent = manager.getRegion(config.market.parentRegion) ?: return "stall_region.parent_missing"
        val root = manager.getRegion(draft.id) ?: return "stall_region.floor_region_missing"
        val pieces = runCatching {
            draft.floorVolume.mapIndexed { index, box -> createFloorRegion(root, parent, index, box) }
        }.getOrElse { return "stall_region.parent_invalid" }
        val previous = manager.regions.values.filter { StallRegionComponentId.isFloor(it.id, draft.id) }
        return if (replaceFloorRegions(manager, previous, pieces)) "stall_region.floor_saved" else "stall_region.save_failed"
    }

    private data class SavePlan(
        val manager: RegionManager,
        val oldRegions: List<ProtectedRegion>,
        val root: ProtectedCuboidRegion,
        val pieces: List<ProtectedCuboidRegion>,
    )
    private data class SavePlanResult(val plan: SavePlan? = null, val error: String? = null)

    private fun createSavePlan(draft: StallRegionDraft): SavePlanResult {
        val manager = manager(draft) ?: return SavePlanResult(error = managerError(draft))
        val parent = manager.getRegion(config.market.parentRegion) ?: return SavePlanResult(error = "stall_region.parent_missing")
        val rootPoint = draft.airVolume.firstOrNull()?.let { BlockVector3.at(it.minX, it.minY, it.minZ) }
            ?: return SavePlanResult(error = "stall_region.no_air")
        val oldRoot = manager.getRegion(draft.id)
        val oldPieces = manager.regions.values.filter { it.id.startsWith(piecePrefix(draft.id)) }
        val root = ProtectedCuboidRegion(draft.id, rootPoint, rootPoint)
        oldRoot?.let(root::copyFrom)
        if (oldRoot == null && runCatching { root.parent = parent }.isFailure) {
            return SavePlanResult(error = "stall_region.parent_invalid")
        }
        root.priority = config.market.stallPriority
        val pieces = draft.airVolume.mapIndexed { index, box ->
            createPiece(draft.id, index, box, parent, root)
        }
        if (pieces.any { it == null }) return SavePlanResult(error = "stall_region.parent_invalid")
        val oldRegions = listOfNotNull(oldRoot) + oldPieces
        return SavePlanResult(SavePlan(manager, oldRegions, root, pieces.filterNotNull()))
    }

    private fun createPiece(
        stallId: String,
        index: Int,
        box: StallRegionBox,
        parent: ProtectedRegion,
        root: ProtectedRegion,
    ): ProtectedCuboidRegion? {
        val piece = ProtectedCuboidRegion(pieceId(stallId, index),
            BlockVector3.at(box.minX, box.minY, box.minZ), BlockVector3.at(box.maxX, box.maxY, box.maxZ))
        piece.copyFrom(root)
        piece.priority = config.market.stallPriority + 1
        return piece.takeIf { runCatching { it.parent = parent }.isSuccess }
    }

    private fun persist(plan: SavePlan, draft: StallRegionDraft) {
        plan.oldRegions.forEach { plan.manager.removeRegion(it.id) }
        plan.manager.addRegion(plan.root)
        plan.pieces.forEach(plan.manager::addRegion)
        check(provisioner.provisionGroup(
            draft.world,
            draft.id,
            plan.pieces.map(ProtectedRegion::getId),
            config.market.stallPriority,
        ))
    }

    private fun rollback(plan: SavePlan) {
        (plan.oldRegions.map(ProtectedRegion::getId) + listOf(plan.root.id) + plan.pieces.map(ProtectedRegion::getId))
            .distinct().forEach(plan.manager::removeRegion)
        plan.oldRegions.forEach(plan.manager::addRegion)
        runCatching { plan.manager.save() }
    }

    private fun createFootprint(id: String, layer: StallRegionLayer, top: Int): ProtectedPolygonalRegion? {
        val floor = layer.floorY ?: return null
        return runCatching {
            ProtectedPolygonalRegion(id, layer.points.map { BlockVector2.at(it.x, it.z) }, floor + 1, top)
        }.getOrNull()
    }

    private fun manager(draft: StallRegionDraft): RegionManager? {
        val world = Bukkit.getWorld(draft.world) ?: return null
        return WorldGuard.getInstance().platform.regionContainer.get(BukkitAdapter.adapt(world))
    }

    private fun managerError(draft: StallRegionDraft): String =
        if (Bukkit.getWorld(draft.world) == null) "stall_region.world_missing" else "stall_region.manager_missing"

    companion object {
        private const val MAX_BLOCKS = 2_000_000
        private const val MAX_CUBOIDS = 2_000
        private const val MAX_AREA = 16_384L
        private fun piecePrefix(id: String) = "${id}__air_"
        private fun pieceId(id: String, index: Int) = "${piecePrefix(id)}${index.toString().padStart(4, '0')}"
    }
}

internal fun isEditableFloorTile(
    tile: BlockVector3,
    interior: Collection<ProtectedRegion>,
    previous: Collection<ProtectedRegion>,
    isSolid: () -> Boolean,
): Boolean {
    // Use the saved interior boundary. Furniture can occupy a block inside that boundary.
    val above = tile.add(0, 1, 0)
    return interior.any { it.contains(above) } && interior.none { it.contains(tile) } &&
        (previous.any { it.contains(tile) } || isSolid())
}

internal fun createFloorRegion(
    root: ProtectedRegion,
    parent: ProtectedRegion,
    index: Int,
    box: StallRegionBox,
): ProtectedCuboidRegion {
    require(box.minY == box.maxY)
    return ProtectedCuboidRegion(
        root.id + StallRegionComponentId.FLOOR + index.toString().padStart(4, '0'),
        BlockVector3.at(box.minX, box.minY, box.minZ),
        BlockVector3.at(box.maxX, box.maxY, box.maxZ),
    ).apply {
        this.parent = parent
        priority = Math.addExact(root.priority, 1)
        owners = DefaultDomain(root.owners)
        members = DefaultDomain(root.members)
        for (flag in listOf(Flags.BUILD, Flags.BLOCK_BREAK, Flags.BLOCK_PLACE)) {
            setFlag(flag, StateFlag.State.ALLOW)
            setFlag(flag.regionGroupFlag, RegionGroup.MEMBERS)
        }
        applyStallInteractionDefaults(this, floor = true)
    }
}

internal fun replaceFloorRegions(
    manager: RegionManager,
    previous: List<ProtectedRegion>,
    pieces: List<ProtectedRegion>,
): Boolean = try {
    previous.forEach { manager.removeRegion(it.id) }
    pieces.forEach(manager::addRegion)
    manager.save()
    true
} catch (_: Exception) {
    pieces.forEach { manager.removeRegion(it.id) }
    previous.forEach(manager::addRegion)
    runCatching { manager.save() }
    false
}

internal object StallRegionOverlap {
    data class TrimResult(val blocks: List<StallAirBlock>, val removedBlocks: Int)

    data class AuditReport(
        val overlaps: List<Pair<String, String>>,
        val unverified: List<Pair<String, String>>,
    )

    fun overlaps(
        editedStallId: String,
        prefix: String,
        parentRegionId: String,
        boxes: List<StallRegionBox>,
        regions: Collection<ProtectedRegion>,
    ): Boolean {
        val occupied = occupiedRegions(editedStallId, prefix, parentRegionId, regions)
        return boxes.any { box -> occupied.any { region -> intersects(box, region) } }
    }

    /** Remove candidate air blocks already protected by another canonical stall; existing regions are read-only. */
    fun trimOverlaps(
        editedStallId: String,
        prefix: String,
        parentRegionId: String,
        blocks: List<StallAirBlock>,
        regions: Collection<ProtectedRegion>,
    ): TrimResult {
        val occupied = occupiedRegions(editedStallId, prefix, parentRegionId, regions)
        if (blocks.isEmpty() || occupied.isEmpty()) return TrimResult(blocks, 0)
        val minX = blocks.minOf(StallAirBlock::x); val maxX = blocks.maxOf(StallAirBlock::x)
        val minY = blocks.minOf(StallAirBlock::y); val maxY = blocks.maxOf(StallAirBlock::y)
        val minZ = blocks.minOf(StallAirBlock::z); val maxZ = blocks.maxOf(StallAirBlock::z)
        val blocksByYAndX = blocks.groupBy(StallAirBlock::y).mapValues { (_, row) -> row.groupBy(StallAirBlock::x) }
        val removed = mutableSetOf<StallAirBlock>()
        occupied.forEach { region ->
            val regionMinX = maxOf(minX, region.minimumPoint.x()); val regionMaxX = minOf(maxX, region.maximumPoint.x())
            val regionMinY = maxOf(minY, region.minimumPoint.y()); val regionMaxY = minOf(maxY, region.maximumPoint.y())
            val regionMinZ = maxOf(minZ, region.minimumPoint.z()); val regionMaxZ = minOf(maxZ, region.maximumPoint.z())
            for (y in regionMinY..regionMaxY) {
                val row = blocksByYAndX[y] ?: continue
                for (x in regionMinX..regionMaxX) {
                    row[x].orEmpty().filterTo(removed) { block ->
                        block.z in regionMinZ..regionMaxZ && block !in removed &&
                            region.contains(BlockVector3.at(block.x, block.y, block.z))
                    }
                }
            }
        }
        return TrimResult(blocks.filterNot(removed::contains), removed.size)
    }

    private fun occupiedRegions(
        editedStallId: String,
        prefix: String,
        parentRegionId: String,
        regions: Collection<ProtectedRegion>,
    ): List<ProtectedRegion> {
        val stallPattern = Regex("${Regex.escape(prefix)}[0-9]+(?:__(?:air|floor)_[0-9]+)?")
        val matching = regions.filter { it.id != parentRegionId && stallPattern.matches(it.id) }
        val rootsWithPieces = matching.filter { it.id.contains("__air_") }.map { it.id.substringBefore("__air_") }.toSet()
        return matching.filter { region ->
            val rootId = StallRegionComponentId.root(region.id)
            rootId != editedStallId && (region.id != rootId || rootId !in rootsWithPieces)
        }
    }

    fun audit(prefix: String, parentRegionId: String, regions: Collection<ProtectedRegion>): AuditReport {
        val stallPattern = Regex("${Regex.escape(prefix)}[0-9]+(?:__(?:air|floor)_[0-9]+)?")
        val matching = regions.filter { it.id != parentRegionId && stallPattern.matches(it.id) }
        val rootsWithPieces = matching.filter { it.id.contains("__air_") }.map { it.id.substringBefore("__air_") }.toSet()
        val byStall = matching.filter { region ->
            val rootId = StallRegionComponentId.root(region.id)
            region.id != rootId || rootId !in rootsWithPieces
        }.groupBy { StallRegionComponentId.root(it.id) }.toSortedMap()
        val ids = byStall.keys.toList()
        val overlaps = sortedSetOf<Pair<String, String>>(compareBy({ it.first }, { it.second }))
        val unverified = sortedSetOf<Pair<String, String>>(compareBy({ it.first }, { it.second }))
        val budget = AuditBudget(MAX_AUDIT_BLOCKS)
        for (firstIndex in ids.indices) {
            for (secondIndex in firstIndex + 1 until ids.size) {
                val pair = ids[firstIndex] to ids[secondIndex]
                when (inspectPair(byStall.getValue(pair.first), byStall.getValue(pair.second), budget)) {
                    PairAuditOutcome.OVERLAP -> overlaps += pair
                    PairAuditOutcome.UNVERIFIED -> unverified += pair
                    PairAuditOutcome.DISJOINT -> Unit
                }
            }
        }
        return AuditReport(overlaps.toList(), unverified.toList())
    }

    private class AuditBudget(var remainingBlocks: Long)

    private enum class PairAuditOutcome { OVERLAP, DISJOINT, UNVERIFIED }

    private fun inspectPair(
        firstRegions: List<ProtectedRegion>,
        secondRegions: List<ProtectedRegion>,
        budget: AuditBudget,
    ): PairAuditOutcome {
        var unverified = false
        for (first in firstRegions) {
            for (second in secondRegions) {
                when (intersects(first, second, budget)) {
                    true -> return PairAuditOutcome.OVERLAP
                    null -> unverified = true
                    false -> Unit
                }
            }
        }
        return if (unverified) PairAuditOutcome.UNVERIFIED else PairAuditOutcome.DISJOINT
    }

    private fun intersects(first: ProtectedRegion, second: ProtectedRegion, budget: AuditBudget): Boolean? {
        val minX = maxOf(first.minimumPoint.x(), second.minimumPoint.x()); val maxX = minOf(first.maximumPoint.x(), second.maximumPoint.x())
        val minY = maxOf(first.minimumPoint.y(), second.minimumPoint.y()); val maxY = minOf(first.maximumPoint.y(), second.maximumPoint.y())
        val minZ = maxOf(first.minimumPoint.z(), second.minimumPoint.z()); val maxZ = minOf(first.maximumPoint.z(), second.maximumPoint.z())
        if (minX > maxX || minY > maxY || minZ > maxZ) return false
        if (first is ProtectedCuboidRegion && second is ProtectedCuboidRegion) return true
        val volume = (maxX.toLong() - minX + 1) * (maxY.toLong() - minY + 1) * (maxZ.toLong() - minZ + 1)
        if (volume > budget.remainingBlocks) return null
        budget.remainingBlocks -= volume
        return (minX..maxX).any { x -> (minY..maxY).any { y ->
            (minZ..maxZ).any { z ->
                val point = BlockVector3.at(x, y, z)
                first.contains(point) && second.contains(point)
            }
        } }
    }

    internal fun intersects(box: StallRegionBox, region: ProtectedRegion): Boolean {
        val minX = maxOf(box.minX, region.minimumPoint.x()); val maxX = minOf(box.maxX, region.maximumPoint.x())
        val minY = maxOf(box.minY, region.minimumPoint.y()); val maxY = minOf(box.maxY, region.maximumPoint.y())
        val minZ = maxOf(box.minZ, region.minimumPoint.z()); val maxZ = minOf(box.maxZ, region.maximumPoint.z())
        if (minX > maxX || minY > maxY || minZ > maxZ) return false
        return (minX..maxX).any { x -> (minY..maxY).any { y ->
            (minZ..maxZ).any { z -> region.contains(BlockVector3.at(x, y, z)) }
        } }
    }

    private const val MAX_AUDIT_BLOCKS = 2_000_000L
}
