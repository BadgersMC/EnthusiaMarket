package net.badgersmc.em.infrastructure.listeners

import com.sk89q.worldedit.bukkit.BukkitAdapter
import com.sk89q.worldguard.WorldGuard
import com.sk89q.worldguard.bukkit.util.Entities
import com.sk89q.worldguard.config.WorldConfiguration
import com.sk89q.worldguard.protection.RegionResultSet
import com.sk89q.worldguard.protection.flags.Flags
import com.sk89q.worldguard.protection.flags.StateFlag
import com.sk89q.worldguard.protection.managers.RegionManager
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion
import com.sk89q.worldguard.protection.regions.ProtectedPolygonalRegion
import com.sk89q.worldguard.protection.regions.ProtectedRegion
import net.badgersmc.em.application.StallAccessSettingsService
import net.badgersmc.em.domain.ports.RegionProvider
import net.badgersmc.em.domain.stall.Stall
import net.badgersmc.em.infrastructure.worldguard.StallRegionComponentId
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.Waterlogged
import org.bukkit.entity.EntityType
import org.bukkit.entity.Tameable
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.CreatureSpawnEvent
import org.bukkit.event.player.PlayerBucketEmptyEvent
import java.util.UUID

/** Bridges WorldGuard's general spawn flag to Paper's narrower player bucket operation. */
@net.badgersmc.nexus.paper.listeners.Listener
internal class StallMobBucketGuard(
    private val regions: StallAccessRegions,
    private val footprints: RegionProvider,
    private val settings: StallAccessSettingsService,
) : Listener, AutoCloseable {
    private val overlays = mutableMapOf<RegionManager, MutableMap<String, ProtectedRegion>>()
    private var pending: Release? = null

    private data class Release(
        val tick: Int, val targets: List<Block>, val type: EntityType, val actor: UUID,
    ) {
        fun matches(location: Location, entityType: EntityType) =
            tick == Bukkit.getCurrentTick() && type == entityType && targets.any { it == location.block }
    }

    fun sync(stall: Stall) {
        val world = Bukkit.getWorld(stall.world) ?: return
        val manager = regionManager(world) ?: return
        val sources = stallRegions(manager, stall.regionId)
        val desired = sources.mapNotNull(::overlay).associateBy(ProtectedRegion::getId)
        reconcileOverlays(manager, PREFIX + stall.regionId, desired)
    }

    private fun stallRegions(manager: RegionManager, root: String): List<ProtectedRegion> {
        val children = manager.regions.values.filter { it.id.startsWith(root + StallRegionComponentId.AIR) }
        return children.ifEmpty { listOfNotNull(manager.getRegion(root)) }
    }

    private fun reconcileOverlays(manager: RegionManager, root: String, desired: Map<String, ProtectedRegion>) {
        val owned = overlays.getOrPut(manager) { mutableMapOf() }
        owned.values.filter { it.id == root || it.id.startsWith(root + StallRegionComponentId.AIR) }
            .filter { it.id !in desired }.forEach { remove(manager, owned, it) }
        desired.values.forEach { installOverlay(manager, owned, it) }
    }

    private fun installOverlay(manager: RegionManager, owned: MutableMap<String, ProtectedRegion>, candidate: ProtectedRegion) {
        val id = candidate.id
        val existing = owned[id]
        if (existing != null) {
            if (manager.getRegion(id) === existing && sameShape(existing, candidate)) return
            remove(manager, owned, existing)
        }
        if (manager.getRegion(id) != null) return
        manager.addRegion(candidate)
        owned[id] = candidate
    }

    private fun sameShape(existing: ProtectedRegion, candidate: ProtectedRegion): Boolean {
        if (existing.priority != candidate.priority) return false
        return existing.minimumPoint == candidate.minimumPoint &&
            existing.maximumPoint == candidate.maximumPoint && existing.points == candidate.points
    }

    private fun regionManager(world: World): RegionManager? =
        WorldGuard.getInstance().platform.regionContainer.get(BukkitAdapter.adapt(world))

    private fun overlay(source: ProtectedRegion): ProtectedRegion? {
        val id = PREFIX + source.id
        val region = when (source) {
            is ProtectedCuboidRegion -> ProtectedCuboidRegion(id, true, source.minimumPoint, source.maximumPoint)
            is ProtectedPolygonalRegion -> ProtectedPolygonalRegion(id, true, source.points, source.minimumPoint.y(), source.maximumPoint.y())
            else -> return null
        }
        region.priority = source.priority
        region.setFlag(Flags.PASSTHROUGH, StateFlag.State.ALLOW)
        region.setFlag(Flags.MOB_SPAWNING, StateFlag.State.ALLOW)
        return region
    }

    private fun remove(manager: RegionManager, owned: MutableMap<String, ProtectedRegion>, overlay: ProtectedRegion) {
        // Cached WorldGuard queries may retain the old object for a short time.
        overlay.setFlag(Flags.MOB_SPAWNING, null)
        if (manager.getRegion(overlay.id) === overlay) manager.removeRegion(overlay.id)
        owned.remove(overlay.id)
    }

    private fun editableStallAt(location: Location): String? {
        val world = location.world ?: return null
        return footprints.regionAt(world.name, location.blockX, location.blockY, location.blockZ)
    }

    private fun permitted(location: Location, actor: UUID): Boolean {
        val stalls = regions.at(location)
        return stalls.isNotEmpty() && editableStallAt(location) != null &&
            stalls.all { settings.mayReleaseMobBucket(it, actor) }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun checkBucket(event: PlayerBucketEmptyEvent) {
        val type = bucketEntities[event.bucket] ?: return
        val fluid = event.block.location
        val targets = spawnTargets(event).map(Block::getLocation)
        if (regions.at(fluid).isEmpty() && targets.all { regions.at(it).isEmpty() }) return
        if (!permitsRelease(fluid, targets, event.player.uniqueId, type)) event.isCancelled = true
    }

    private fun permitsRelease(fluid: Location, targets: List<Location>, actor: UUID, type: EntityType): Boolean {
        val stall = editableStallAt(fluid) ?: return false
        if (!permitted(fluid, actor)) return false
        if (targets.any { editableStallAt(it) != stall || !permitted(it, actor) }) return false
        return targets.all { worldGuardAllowsSpawn(it, type) }
    }

    private fun worldGuardAllowsSpawn(location: Location, type: EntityType): Boolean {
        val world = location.world ?: return false
        val global = WorldGuard.getInstance().platform.globalStateManager
        if (global.activityHaltToggle) return false
        val config = global.get(BukkitAdapter.adapt(world))
        if (worldBlocksType(config, type)) return false
        return !checksRegionSpawns(global.useRegionsCreatureSpawnEvent, config) || regionAllowsSpawn(location, type)
    }

    private fun worldBlocksType(config: WorldConfiguration, type: EntityType): Boolean =
        BukkitAdapter.adapt(type)?.let { it in config.blockCreatureSpawn } == true

    private fun checksRegionSpawns(enabled: Boolean, config: WorldConfiguration): Boolean =
        enabled && config.useRegions

    private fun regionAllowsSpawn(location: Location, type: EntityType): Boolean {
        val platform = WorldGuard.getInstance().platform
        val query = platform.regionContainer.createQuery().getApplicableRegions(BukkitAdapter.adapt(location))
        if (!query.testState(null, Flags.MOB_SPAWNING)) return false
        val entity = BukkitAdapter.adapt(type) ?: return true
        return entity !in query.queryValue(null, Flags.DENY_SPAWN).orEmpty()
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun rememberBucket(event: PlayerBucketEmptyEvent) {
        val type = bucketEntities[event.bucket] ?: return
        val targets = spawnTargets(event)
        val actor = event.player.uniqueId
        if (targets.any { permitted(it.location, actor) }) {
            pending = Release(Bukkit.getCurrentTick(), targets, type, actor)
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    fun enforceSpawn(event: CreatureSpawnEvent) {
        val location = event.location
        val world = location.world ?: return
        val manager = regionManager(world) ?: return
        val regions = regionsWithOverlay(manager, location) ?: return
        if (spawnIsDenied(event, world, regions)) event.isCancelled = true
    }

    private fun regionsWithOverlay(manager: RegionManager, location: Location): SpawnRegions? {
        val owned = overlays[manager] ?: return null
        val applicable = manager.getApplicableRegions(BukkitAdapter.asBlockVector(location)).regions
        if (applicable.none { owned[it.id] === it }) return null
        return SpawnRegions(applicable, owned, manager.getRegion("__global__"))
    }

    private data class SpawnRegions(
        val applicable: Set<ProtectedRegion>,
        val overlays: Map<String, ProtectedRegion>,
        val global: ProtectedRegion?,
    ) {
        fun originalAllowsSpawning(): Boolean {
            val original = applicable.filterNot { overlays[it.id] === it }.toMutableList()
            return RegionResultSet(original, global).testState(null, Flags.MOB_SPAWNING)
        }
    }

    private fun spawnIsDenied(event: CreatureSpawnEvent, world: World, regions: SpawnRegions): Boolean {
        val release = consumeMatchingRelease(event)
        if (release != null) return !permitted(event.location, release.actor)
        return requiresOriginalSpawnPolicy(event, world) && !regions.originalAllowsSpawning()
    }

    private fun consumeMatchingRelease(event: CreatureSpawnEvent): Release? {
        if (event.spawnReason != CreatureSpawnEvent.SpawnReason.BUCKET) return null
        val release = pending ?: return null
        if (!release.matches(event.location, event.entityType)) return null
        pending = null
        return release
    }

    private fun requiresOriginalSpawnPolicy(event: CreatureSpawnEvent, world: World): Boolean {
        val global = WorldGuard.getInstance().platform.globalStateManager
        val config = global.get(BukkitAdapter.adapt(world))
        return checksRegionSpawns(global.useRegionsCreatureSpawnEvent, config) && !bypassesRegionSpawnPolicy(event, config)
    }

    private fun bypassesRegionSpawnPolicy(event: CreatureSpawnEvent, config: WorldConfiguration): Boolean {
        if (!config.blockPluginSpawning && Entities.isPluginSpawning(event.spawnReason)) return true
        return config.allowTamedSpawns && (event.entity as? Tameable)?.isTamed == true
    }

    override fun close() {
        overlays.forEach { (manager, owned) -> owned.values.toList().forEach { remove(manager, owned, it) } }
        overlays.clear()
        pending = null
    }

    companion object {
        private const val PREFIX = "em_mob_bucket_"
        // These liquid containers have no Bukkit Waterlogged property.
        private val aquaticContainers = setOf(Material.KELP, Material.KELP_PLANT, Material.SEAGRASS, Material.TALL_SEAGRASS)

        private fun spawnTargets(event: PlayerBucketEmptyEvent): List<Block> {
            val block = spawnBlock(event)
            // A collision at the top of the spawn block can raise the mob into the block above.
            return if (block.collisionShape.boundingBoxes.any { it.maxY >= 1.0 })
                listOf(block, block.getRelative(BlockFace.UP)) else listOf(block)
        }

        internal fun spawnBlock(event: PlayerBucketEmptyEvent): Block {
            if (event.bucket == Material.SULFUR_CUBE_BUCKET) return event.block
            val clicked = event.blockClicked
            // Paper tries the clicked liquid container first. If fluid falls back to
            // the adjacent block, the mob still spawns at that original target.
            return if (clicked.type in aquaticContainers || clicked.blockData is Waterlogged) clicked else event.block
        }

        internal val bucketEntities = mapOf(
            Material.AXOLOTL_BUCKET to EntityType.AXOLOTL,
            Material.COD_BUCKET to EntityType.COD,
            Material.PUFFERFISH_BUCKET to EntityType.PUFFERFISH,
            Material.SALMON_BUCKET to EntityType.SALMON,
            Material.SULFUR_CUBE_BUCKET to EntityType.SULFUR_CUBE,
            Material.TADPOLE_BUCKET to EntityType.TADPOLE,
            Material.TROPICAL_FISH_BUCKET to EntityType.TROPICAL_FISH,
        )
    }
}
