package net.badgersmc.em.infrastructure.listeners

import com.sk89q.worldedit.bukkit.BukkitAdapter
import com.sk89q.worldguard.WorldGuard
import net.badgersmc.em.domain.stall.Stall
import net.badgersmc.em.domain.stall.StallRepository
import net.badgersmc.em.infrastructure.worldguard.StallRegionComponentId
import org.bukkit.Location

internal fun findShopCreationStall(location: Location, stalls: StallRepository): Stall? {
    val world = location.world ?: return null
    val manager = WorldGuard.getInstance().platform.regionContainer.get(BukkitAdapter.adapt(world)) ?: return null
    val applicable = manager.getApplicableRegions(BukkitAdapter.asBlockVector(location))
    return resolveShopCreationStall(world.name, applicable.asSequence().map { it.id }, stalls)
}

internal fun resolveShopCreationStall(world: String, regionIds: Sequence<String>, stalls: StallRepository): Stall? =
    regionIds
        .map(StallRegionComponentId::root)
        .distinct()
        .firstNotNullOfOrNull { stalls.findByRegion(world, it) }
