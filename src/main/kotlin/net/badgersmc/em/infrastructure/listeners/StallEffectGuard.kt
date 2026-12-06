package net.badgersmc.em.infrastructure.listeners

import net.badgersmc.em.application.StallAccessSettingsService
import net.badgersmc.em.domain.stall.StallCapability
import net.badgersmc.nexus.annotations.Component
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.WorldBorder
import org.bukkit.block.Block
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityPotionEffectEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import java.util.UUID

/** Suppress existing selected effects; restoration retains only unexpired original duration. */
@Component
@net.badgersmc.nexus.paper.listeners.Listener
class StallEffectGuard(
    private val plugin: JavaPlugin,
    private val regions: StallAccessRegions,
    private val access: StallAccessSettingsService,
    private val permissions: StallAccessListener,
) : Listener, AutoCloseable {
    private data class Held(val effect: PotionEffect, val expiresAt: Long?) {
        fun remaining(now: Long): PotionEffect? {
            val ticks = duration(now) ?: return null
            return PotionEffect(
                effect.type, ticks, effect.amplifier, effect.isAmbient, effect.hasParticles(), effect.hasIcon(),
            )
        }
        private fun duration(now: Long): Int? {
            val deadline = expiresAt ?: return -1
            val ticks = ((deadline - now) / 50).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
            return ticks.takeIf { it > 0 }
        }
    }
    private val held = mutableMapOf<UUID, MutableMap<PotionEffectType, Held>>()
    private val changing = mutableSetOf<UUID>()
    private val task = Bukkit.getScheduler().runTaskTimer(plugin, Runnable {
        Bukkit.getOnlinePlayers().forEach { reconcile(it) }
    }, 1L, 10L)

    private fun blocked(player: Player): Set<String> = regions.at(player.location)
        .filter { it.state in setOf(net.badgersmc.em.domain.stall.StallState.OWNED, net.badgersmc.em.domain.stall.StallState.GRACE) }
        .flatMap { access.current(it).blockedEffects }.toSet()

    internal fun reconcile(player: Player, now: Long = System.currentTimeMillis()) {
        val blocked = blocked(player)
        val effects = held.getOrPut(player.uniqueId) { mutableMapOf() }
        player.activePotionEffects.filter { it.type.name in blocked }.forEach { effect ->
            effects.putIfAbsent(effect.type, Held(effect, if (effect.isInfinite) null else now + effect.duration.toLong() * 50))
            change(player) { player.removePotionEffect(effect.type) }
        }
        effects.keys.filter { it.name !in blocked }.forEach { type ->
            restoreEffect(player, effects.remove(type)?.remaining(now))
        }
        if (effects.isEmpty()) held.remove(player.uniqueId)
        reconcileEntry(player)
    }

    private fun restoreEffect(player: Player, effect: PotionEffect?) {
        if (effect == null || player.getPotionEffect(effect.type) != null) return
        change(player) { player.addPotionEffect(effect) }
    }

    private fun reconcileEntry(player: Player) {
        val origin = player.location
        if (permissions.allowed(player, origin, StallCapability.ENTRY)) return
        escapeDestination(player, origin)?.let { player.teleport(it) }
    }

    private fun escapeDestination(player: Player, origin: Location): Location? {
        val world = origin.world ?: return null
        // Prefer a walkway on the current level before trying stairs or another level.
        val validHeights = (world.minHeight + 1) until (world.maxHeight - 1)
        for (dy in exitHeights) {
            val y = origin.blockY + dy
            if (y !in validHeights) continue
            val exit = exitOnLevel(player, origin, world, y)
            if (exit != null) return exit
        }
        return null
    }

    private fun exitOnLevel(player: Player, origin: Location, world: World, y: Int): Location? {
        val border = world.worldBorder
        for ((dx, dz) in exitColumns) {
            val x = origin.blockX + dx
            val z = origin.blockZ + dz
            if (!world.isChunkLoaded(x shr 4, z shr 4)) continue
            val location = Location(world, x + 0.5, y.toDouble(), z + 0.5, origin.yaw, origin.pitch)
            if (canLand(player, location, border)) return location
        }
        return null
    }

    private fun canLand(player: Player, location: Location, border: WorldBorder): Boolean =
        border.isInside(location) && safeLanding(location) &&
            permissions.allowed(player, location, StallCapability.ENTRY)

    private fun safeLanding(location: Location): Boolean {
        val feet = location.block
        val floor = feet.getRelative(0, -1, 0)
        return floor.type.isSolid && floor.type !in hazardousLandingBlocks &&
            clearLandingBlock(feet) && clearLandingBlock(feet.getRelative(0, 1, 0))
    }

    private fun clearLandingBlock(block: Block): Boolean =
        block.isPassable && !block.isLiquid && block.type !in hazardousLandingBlocks

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onEffect(event: EntityPotionEffectEvent) {
        val player = event.entity as? Player ?: return
        if (player.uniqueId in changing) return
        val effect = event.newEffect ?: return
        val stalls = regions.at(player.location).filter {
            it.state in setOf(net.badgersmc.em.domain.stall.StallState.OWNED, net.badgersmc.em.domain.stall.StallState.GRACE)
        }
        val incoming = event.cause in setOf(EntityPotionEffectEvent.Cause.POTION_SPLASH, EntityPotionEffectEvent.Cause.AREA_EFFECT_CLOUD)
        if (stalls.any { blocksIncoming(access.current(it), effect.type.name, incoming) }) event.isCancelled = true
    }

    private fun blocksIncoming(settings: net.badgersmc.em.domain.stall.StallAccessSettings, effect: String, incoming: Boolean): Boolean =
        effect in settings.blockedEffects || (incoming && !settings.allowIncomingPotions)

    @EventHandler fun onDeath(event: PlayerDeathEvent) { held.remove(event.entity.uniqueId) }
    @EventHandler fun onQuit(event: PlayerQuitEvent) { restore(event.player) }

    private fun restore(player: Player) {
        val effects = held.remove(player.uniqueId) ?: return
        effects.values.mapNotNull { it.remaining(System.currentTimeMillis()) }.forEach { effect ->
            if (player.getPotionEffect(effect.type) == null) change(player) { player.addPotionEffect(effect) }
        }
    }

    private fun change(player: Player, action: () -> Unit) {
        changing.add(player.uniqueId)
        try { action() } finally { changing.remove(player.uniqueId) }
    }

    override fun close() {
        task.cancel()
        Bukkit.getOnlinePlayers().forEach(::restore)
        held.clear()
    }

    private companion object {
        const val EXIT_RADIUS = 16
        val exitHeights = listOf(0, -1, 1, -2, 2, -3, 3)
        val exitColumns = (-EXIT_RADIUS..EXIT_RADIUS).flatMap { x ->
            (-EXIT_RADIUS..EXIT_RADIUS).mapNotNull { z ->
                (x to z).takeIf { x * x + z * z in 1..EXIT_RADIUS * EXIT_RADIUS }
            }
        }.sortedBy { (x, z) -> x * x + z * z }
        val hazardousLandingBlocks = setOf(
            Material.FIRE, Material.SOUL_FIRE, Material.CACTUS, Material.MAGMA_BLOCK,
            Material.CAMPFIRE, Material.SOUL_CAMPFIRE, Material.SWEET_BERRY_BUSH,
            Material.WITHER_ROSE, Material.POWDER_SNOW, Material.NETHER_PORTAL, Material.END_PORTAL,
            Material.BUBBLE_COLUMN, Material.POINTED_DRIPSTONE,
        )
    }
}
