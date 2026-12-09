package net.badgersmc.em.infrastructure.listeners

import com.sk89q.worldedit.bukkit.BukkitAdapter
import com.sk89q.worldguard.WorldGuard
import com.sk89q.worldguard.bukkit.util.Entities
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
        val manager = WorldGuard.getInstance().platform.regionContainer.get(BukkitAdapter.adapt(world)) ?: return
        val root = manager.getRegion(stall.regionId)
        val children = manager.regions.values.filter { it.id.startsWith(stall.regionId + StallRegionComponentId.AIR) }
        val sources = children.ifEmpty { listOfNotNull(root) }
        val owned = overlays.getOrPut(manager) { mutableMapOf() }
        val desired = sources.mapNotNull { source -> overlay(source)?.let { it.id to it } }.toMap()
        val rootId = PREFIX + stall.regionId
        owned.values.filter { it.id == rootId || it.id.startsWith(rootId + StallRegionComponentId.AIR) }
            .filter { it.id !in desired }.forEach { remove(manager, owned, it) }
        for ((id, candidate) in desired) {
            val existing = owned[id]
            if (existing != null && manager.getRegion(id) === existing && existing.priority == candidate.priority &&
                existing.minimumPoint == candidate.minimumPoint && existing.maximumPoint == candidate.maximumPoint &&
                existing.points == candidate.points) continue
            if (existing != null) remove(manager, owned, existing)
            if (manager.getRegion(id) != null) continue
            manager.addRegion(candidate)
            owned[id] = candidate
        }
    }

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
        val actor = event.player.uniqueId
        val stall = editableStallAt(fluid)
        if (stall == null || !permitted(fluid, actor) ||
            targets.any { editableStallAt(it) != stall || !permitted(it, actor) } ||
            targets.any { !worldGuardAllowsSpawn(it, type) }
        ) event.isCancelled = true
    }

    private fun worldGuardAllowsSpawn(location: Location, type: EntityType): Boolean {
        val world = location.world ?: return false
        val platform = WorldGuard.getInstance().platform
        val global = platform.globalStateManager
        if (global.activityHaltToggle) return false
        val config = global.get(BukkitAdapter.adapt(world))
        val entity = BukkitAdapter.adapt(type)
        if (entity != null && entity in config.blockCreatureSpawn) return false
        if (!global.useRegionsCreatureSpawnEvent || !config.useRegions) return true
        val query = platform.regionContainer.createQuery().getApplicableRegions(BukkitAdapter.adapt(location))
        return query.testState(null, Flags.MOB_SPAWNING) &&
            (entity == null || entity !in query.queryValue(null, Flags.DENY_SPAWN).orEmpty())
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
        val wg = WorldGuard.getInstance()
        val wgWorld = BukkitAdapter.adapt(world)
        val manager = wg.platform.regionContainer.get(wgWorld) ?: return
        val owned = overlays[manager] ?: return
        val applicable = manager.getApplicableRegions(BukkitAdapter.asBlockVector(location)).regions
        if (applicable.none { owned[it.id] === it }) return
        if (event.spawnReason == CreatureSpawnEvent.SpawnReason.BUCKET) {
            val release = pending
            if (release != null && release.matches(location, event.entityType)) {
                pending = null
                if (!permitted(location, release.actor)) event.isCancelled = true
                return
            }
        }

        val global = wg.platform.globalStateManager
        val config = global.get(wgWorld)
        if (!global.useRegionsCreatureSpawnEvent || !config.useRegions) return
        if (!config.blockPluginSpawning && Entities.isPluginSpawning(event.spawnReason)) return
        if (config.allowTamedSpawns && (event.entity as? Tameable)?.isTamed == true) return

        val original = applicable.filterNot { owned[it.id] === it }.toMutableList()
        if (!RegionResultSet(original, manager.getRegion("__global__")).testState(null, Flags.MOB_SPAWNING)) {
            event.isCancelled = true
        }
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
