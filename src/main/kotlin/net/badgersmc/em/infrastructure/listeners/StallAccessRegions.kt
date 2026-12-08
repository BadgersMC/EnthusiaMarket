package net.badgersmc.em.infrastructure.listeners

import com.sk89q.worldedit.bukkit.BukkitAdapter
import com.sk89q.worldguard.WorldGuard
import net.badgersmc.em.application.StallAccessIndex
import net.badgersmc.em.domain.ports.RegionProvider.RegionBounds
import net.badgersmc.em.domain.stall.Stall
import net.badgersmc.em.infrastructure.worldguard.StallRegionComponentId
import net.badgersmc.nexus.annotations.Component
import org.bukkit.Location
import org.bukkit.World

/** All overlapping stall policies apply; event lookups never read persistence. */
@Component
open class StallAccessRegions(private val index: StallAccessIndex) {
    open fun at(location: Location): List<Stall> {
        val world = location.world ?: return emptyList()
        val manager = WorldGuard.getInstance().platform.regionContainer.get(BukkitAdapter.adapt(world)) ?: return emptyList()
        return manager.getApplicableRegions(BukkitAdapter.asBlockVector(location)).mapNotNull {
            val logicalId = StallRegionComponentId.root(it.id)
            index.cached(world.name, logicalId)
        }.distinctBy { it.id.value }
    }

    open fun inspectionBounds(world: World, stall: Stall): List<RegionBounds> {
        val manager = WorldGuard.getInstance().platform.regionContainer.get(BukkitAdapter.adapt(world)) ?: return emptyList()
        return manager.regions.values.asSequence()
            .filter { StallRegionComponentId.root(it.id) == stall.regionId }
            .map {
                val min = it.minimumPoint
                val max = it.maximumPoint
                RegionBounds(min.x(), min.y(), min.z(), max.x(), max.y(), max.z())
            }.toList()
    }
}
