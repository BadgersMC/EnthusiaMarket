package net.badgersmc.em.infrastructure.listeners

import net.badgersmc.em.config.EnthusiaMarketConfig
import net.badgersmc.em.domain.ports.MarketMutationGate
import net.badgersmc.em.domain.ports.RegionProvisioner
import net.badgersmc.em.domain.stall.StallId
import net.badgersmc.em.domain.stall.StallRepository
import net.badgersmc.em.domain.stall.StallState
import net.badgersmc.nexus.annotations.Component
import net.badgersmc.nexus.i18n.LangService
import org.bukkit.Bukkit
import org.bukkit.block.Block
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockDamageEvent
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.plugin.Plugin
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

internal data class StallRegionPoint(val x: Int, val z: Int)
internal data class StallRegionLayer(val points: MutableList<StallRegionPoint> = mutableListOf(), var floorY: Int? = null)
internal data class StallRegionDraft(
    val world: String,
    val id: String,
    val layers: MutableList<StallRegionLayer> = mutableListOf(StallRegionLayer()),
    var topY: Int? = null,
    var airVolume: List<StallRegionBox> = emptyList(),
    var floorVolume: List<StallRegionBox> = emptyList(),
    var overlapTrimmedBlocks: Int = 0,
    var revision: Int = 0,
    var previewedRevision: Int? = null,
    var previewedAt: Instant? = null,
    var previewedAirVolume: List<StallRegionBox>? = null,
    var previewedFloorVolume: List<StallRegionBox>? = null,
    var previewedTrimmedBlocks: Int? = null,
    val floorOnly: Boolean = false,
)

/** In-game polygon selection, private preview and explicit save flow (REQ-410). */
@Component
@net.badgersmc.nexus.paper.listeners.Listener
class StallRegionEditor(
    private val config: EnthusiaMarketConfig,
    provisioner: RegionProvisioner,
    private val stalls: StallRepository,
    private val lang: LangService,
    plugin: Plugin,
    private val mutationGate: MarketMutationGate = MarketMutationGate.Open,
) : Listener {
    private val drafts = ConcurrentHashMap<UUID, StallRegionDraft>()
    private val writer = StallRegionWorldGuardWriter(config, provisioner)
    private val renderer = StallRegionPreviewRenderer(plugin)

    fun active(player: Player): Boolean = drafts.containsKey(player.uniqueId)

    fun begin(player: Player, id: String, floorOnly: Boolean = false): String {
        if (!id.matches(Regex("${Regex.escape(config.market.regionPrefix)}[0-9]+"))) return "stall_region.bad_id"
        if (Bukkit.getWorld(config.market.world) == null) return "stall_region.world_missing"
        if (floorOnly) floorTargetError(id)?.let { return it }
        renderer.stop(player)
        drafts[player.uniqueId] = StallRegionDraft(config.market.world, id, floorOnly = floorOnly)
        return if (floorOnly) "stall_region.floor_started" else "stall_region.started"
    }

    fun addPoint(player: Player, block: Block): String {
        val draft = drafts[player.uniqueId] ?: return "stall_region.not_editing"
        val layer = draft.layers.last()
        val problem = StallRegionDraftValidation.pointError(draft, layer, block)
            ?: StallRegionDraftValidation.pointShapeError(layer, StallRegionPoint(block.x, block.z))
        if (problem != null) return problem
        layer.floorY = layer.floorY ?: block.y
        layer.points += StallRegionPoint(block.x, block.z)
        draft.invalidate()
        player.sendMessage(lang.msg("stall_region.point_added", "count" to layer.points.size, "floor" to draft.layers.size, "x" to block.x, "y" to block.y, "z" to block.z))
        renderer.render(player, draft)
        return ""
    }

    fun undo(player: Player): String {
        val draft = drafts[player.uniqueId] ?: return "stall_region.not_editing"
        val layer = draft.layers.last()
        if (layer.points.isEmpty()) return "stall_region.no_points"
        layer.points.removeAt(layer.points.lastIndex)
        if (layer.points.isEmpty()) layer.floorY = null
        draft.invalidate()
        renderer.render(player, draft)
        return "stall_region.point_removed"
    }

    fun addFloor(player: Player): String {
        val draft = drafts[player.uniqueId] ?: return "stall_region.not_editing"
        if (!StallRegionDraftValidation.validLayer(draft.layers.last())) return "stall_region.need_polygon"
        if (draft.layers.size >= MAX_LAYERS) return "stall_region.floor_limit"
        draft.layers += StallRegionLayer()
        draft.invalidate()
        return "stall_region.floor_added"
    }

    fun removeFloor(player: Player): String {
        val draft = drafts[player.uniqueId] ?: return "stall_region.not_editing"
        if (draft.layers.size <= 1) return "stall_region.floor_required"
        draft.layers.removeAt(draft.layers.lastIndex)
        draft.invalidate()
        renderer.render(player, draft)
        return "stall_region.floor_removed"
    }

    fun setTop(player: Player, y: Int): String {
        val draft = drafts[player.uniqueId] ?: return "stall_region.not_editing"
        if (draft.floorOnly) return "stall_region.floor_no_height"
        StallRegionDraftValidation.topError(draft, y)?.let { return it }
        draft.topY = y
        draft.invalidate()
        renderer.render(player, draft)
        return "stall_region.height_set"
    }

    fun preview(player: Player): String {
        val draft = drafts[player.uniqueId] ?: return "stall_region.not_editing"
        draft.clearPreview()
        draft.airVolume = emptyList()
        draft.floorVolume = emptyList()
        draft.overlapTrimmedBlocks = 0
        writer.validate(draft)?.let { return it }
        draft.previewedRevision = draft.revision
        draft.previewedAt = Instant.now()
        draft.previewedAirVolume = draft.airVolume.toList()
        draft.previewedFloorVolume = draft.floorVolume.toList()
        draft.previewedTrimmedBlocks = draft.overlapTrimmedBlocks
        renderer.render(player, draft, repeated = true)
        return if (draft.floorOnly) "stall_region.floor_previewed" else "stall_region.previewed"
    }

    fun confirm(player: Player): String {
        val draft = drafts[player.uniqueId] ?: return "stall_region.not_editing"
        if (!hasFreshPreview(draft)) return "stall_region.preview_required"
        if (draft.floorOnly) floorTargetError(draft.id)?.let { return it }
        writer.validate(draft)?.let { return it }
        if (draft.airVolume != draft.previewedAirVolume || draft.floorVolume != draft.previewedFloorVolume ||
            draft.overlapTrimmedBlocks != draft.previewedTrimmedBlocks
        ) {
            draft.clearPreview()
            renderer.render(player, draft, repeated = true)
            return "stall_region.preview_changed"
        }
        val result = writer.save(draft)
        if (result != "stall_region.saved" && result != "stall_region.floor_saved") return result
        drafts.remove(player.uniqueId)
        renderer.stop(player)
        return result
    }

    private fun floorTargetError(id: String): String? {
        val stall = stalls.findById(StallId(id)) ?: return "stall_region.market_missing"
        if (stall.world != config.market.world || stall.regionId != id) return "stall_region.market_mismatch"
        return if (stall.state == StallState.MODERATION_HOLD || mutationGate.isStallLocked(id)) {
            "stall_region.floor_locked"
        } else null
    }

    private fun hasFreshPreview(draft: StallRegionDraft): Boolean {
        val previewAt = draft.previewedAt ?: return false
        return draft.previewedRevision == draft.revision && !Instant.now().isAfter(previewAt.plusSeconds(PREVIEW_TTL_SECONDS))
    }

    fun cancel(player: Player): String {
        if (drafts.remove(player.uniqueId) == null) return "stall_region.not_editing"
        renderer.stop(player)
        return "stall_region.cancelled"
    }

    fun delete(id: String): String {
        if (!id.matches(Regex("${Regex.escape(config.market.regionPrefix)}[0-9]+"))) return "stall_region.bad_id"
        val stall = stalls.findById(StallId(id)) ?: return "stall_region.market_missing"
        if (stall.world != config.market.world || stall.regionId != id) return "stall_region.market_mismatch"
        if (stall.state != StallState.UNOWNED) return "stall_region.not_unowned"
        return writer.delete(id) { stalls.deleteIfUnowned(stall.id) }
    }

    internal fun auditOverlaps(): Pair<String, StallRegionOverlap.AuditReport?> = writer.auditOverlaps()

    @EventHandler
    fun onSelect(event: PlayerInteractEvent) {
        val player = event.player
        if (!StallRegionDraftValidation.canSelect(event, ::active)) return
        when (event.action) {
            Action.LEFT_CLICK_BLOCK -> {
                event.isCancelled = true
                event.clickedBlock?.let { addPoint(player, it) }?.takeIf(String::isNotEmpty)?.let { player.sendMessage(lang.msg(it)) }
            }
            Action.RIGHT_CLICK_BLOCK -> {
                event.isCancelled = true
                player.sendMessage(lang.msg(undo(player)))
            }
            else -> Unit
        }
    }

    @EventHandler fun onBreak(event: BlockBreakEvent) { cancelInEditingMode(event.player, event) }
    @EventHandler fun onDamage(event: BlockDamageEvent) { cancelInEditingMode(event.player, event) }
    @EventHandler fun onQuit(event: PlayerQuitEvent) { drafts.remove(event.player.uniqueId); renderer.stop(event.player) }
    @EventHandler fun onWorldChange(event: PlayerChangedWorldEvent) { drafts.remove(event.player.uniqueId); renderer.stop(event.player) }

    private fun cancelInEditingMode(player: Player, event: org.bukkit.event.Cancellable) {
        if (active(player) && player.hasPermission(REGION_PERMISSION)) event.isCancelled = true
    }

    fun overlapTrimmedBlocks(player: Player): Int = drafts[player.uniqueId]?.overlapTrimmedBlocks ?: 0

    companion object {
        private const val MAX_LAYERS = 16
        private const val PREVIEW_TTL_SECONDS = 30L
        private const val REGION_PERMISSION = "enthusiamarket.admin.region"
    }
}

/** Selection and draft checks kept separate from event orchestration. */
internal object StallRegionDraftValidation {
    private const val MAX_POINTS = 64
    private const val MAX_SPAN = 128

    fun pointError(draft: StallRegionDraft, layer: StallRegionLayer, block: Block): String? =
        wrongWorld(draft, block) ?: invalidFloor(block, draft.floorOnly) ?: mismatchedFloor(layer, block)

    private fun wrongWorld(draft: StallRegionDraft, block: Block): String? =
        if (block.world.name != draft.world) "stall_region.wrong_world" else null

    private fun invalidFloor(block: Block, floorOnly: Boolean): String? {
        if (floorOnly) return if (block.type.isSolid) null else "stall_region.floor_solid_only"
        return if (!block.type.isSolid || !block.getRelative(0, 1, 0).isPassable) "stall_region.floor_only" else null
    }

    private fun mismatchedFloor(layer: StallRegionLayer, block: Block): String? =
        if (layer.floorY != null && layer.floorY != block.y) "stall_region.floor_mismatch" else null

    fun pointShapeError(layer: StallRegionLayer, point: StallRegionPoint): String? =
        duplicatePoint(layer, point) ?: pointLimit(layer) ?: spanError(layer, point) ?: polygonError(layer, point)

    private fun duplicatePoint(layer: StallRegionLayer, point: StallRegionPoint): String? =
        if (point in layer.points) "stall_region.duplicate_point" else null

    private fun pointLimit(layer: StallRegionLayer): String? =
        if (layer.points.size >= MAX_POINTS) "stall_region.point_limit" else null

    private fun spanError(layer: StallRegionLayer, point: StallRegionPoint): String? {
        val first = layer.points.firstOrNull() ?: return null
        return if (kotlin.math.abs(point.x - first.x) > MAX_SPAN || kotlin.math.abs(point.z - first.z) > MAX_SPAN) {
            "stall_region.span_limit"
        } else null
    }

    private fun polygonError(layer: StallRegionLayer, point: StallRegionPoint): String? =
        if (layer.points.size >= 2 && !StallPolygonGeometry.valid(layer.points + point)) "stall_region.invalid_polygon" else null

    fun validHeight(world: org.bukkit.World, floor: Int, y: Int): Boolean =
        y > floor && y < world.maxHeight && y >= world.minHeight

    fun validLayer(layer: StallRegionLayer): Boolean = layer.floorY != null && StallPolygonGeometry.valid(layer.points)

    fun validDraftPolygon(draft: StallRegionDraft): Boolean = draft.layers.all(::validLayer)

    fun topError(draft: StallRegionDraft, y: Int): String? {
        val world = Bukkit.getWorld(draft.world) ?: return "stall_region.world_missing"
        if (draft.layers.any { it.floorY == null }) return "stall_region.mark_floor_first"
        if (draft.layers.any { y <= requireNotNull(it.floorY) } || y >= world.maxHeight || y < world.minHeight) return "stall_region.bad_height"
        return if (validDraftPolygon(draft)) null else "stall_region.need_polygon"
    }

    fun canSelect(event: PlayerInteractEvent, isActive: (Player) -> Boolean): Boolean =
        event.hand == EquipmentSlot.HAND && isActive(event.player) && event.player.hasPermission("enthusiamarket.admin.region")
}

private fun StallRegionDraft.invalidate() {
        revision++
        clearPreview()
        airVolume = emptyList()
        floorVolume = emptyList()
        overlapTrimmedBlocks = 0
    }

private fun StallRegionDraft.clearPreview() {
        previewedRevision = null
        previewedAt = null
        previewedAirVolume = null
        previewedFloorVolume = null
        previewedTrimmedBlocks = null
    }
