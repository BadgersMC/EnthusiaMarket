package net.badgersmc.em.infrastructure.listeners

import com.github.retrooper.packetevents.PacketEvents
import com.github.retrooper.packetevents.protocol.entity.data.EntityData
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata
import net.badgersmc.nexus.annotations.Component
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.player.PlayerBucketEmptyEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.plugin.Plugin

@net.badgersmc.nexus.paper.listeners.Listener
@Component
class SnowResync(private val plugin: Plugin) : Listener {
    private val queue = SnowCorrections<Player, Block>()

    @EventHandler(priority = EventPriority.MONITOR)
    fun bucket(event: PlayerBucketEmptyEvent) {
        if (event.bucket == Material.POWDER_SNOW_BUCKET) correct(event.player, event.block, event.bucket, event.isCancelled)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun interact(event: PlayerInteractEvent) {
        if (event.action != Action.RIGHT_CLICK_BLOCK || event.material != Material.POWDER_SNOW_BUCKET ||
            event.useItemInHand() != Event.Result.DENY) return
        val clicked = event.clickedBlock ?: return
        correct(event.player, clicked, event.material)
        correct(event.player, clicked.getRelative(event.blockFace), event.material)
    }

    private fun correct(player: Player, block: Block, material: Material, denied: Boolean = true) {
        queue.request(player, block, denied, material, { task ->
            plugin.server.scheduler.runTask(plugin, Runnable { task() })
        }) { blocks ->
            if (!player.isOnline) return@request
            val here = player.location
            val nearby = blocks.filter {
                it.world == here.world && it.world.isChunkLoaded(it.x shr 4, it.z shr 4) &&
                    it.location.distanceSquared(here) <= 144
            }
            if (nearby.isEmpty()) return@request
            nearby.forEach { player.sendBlockChange(it.location, it.blockData) }
            if (plugin.server.pluginManager.isPluginEnabled("packetevents")) FrozenMetadata.refresh(player)
        }
    }
}

// Isolate the optional dependency. Never change actual freeze ticks or force a thaw.
private object FrozenMetadata {
    private const val TICKS_FROZEN = 7 // Entity metadata on 26.3
    fun refresh(player: Player) {
        val ticks = EntityData(TICKS_FROZEN, EntityDataTypes.INT, player.freezeTicks)
        PacketEvents.getAPI().playerManager.sendPacket(player,
            WrapperPlayServerEntityMetadata(player.entityId, listOf(ticks)))
    }
}

internal class SnowCorrections<K, B> {
    private val pending = mutableMapOf<K, MutableSet<B>>()

    fun request(key: K, pos: B, denied: Boolean, material: Material,
                schedule: (() -> Unit) -> Unit, send: (Set<B>) -> Unit) {
        if (!denied || material != Material.POWDER_SNOW_BUCKET) return
        val positions = pending[key]
        if (positions != null) {
            if (positions.size < 16) positions.add(pos)
            return
        }
        pending[key] = linkedSetOf(pos)
        schedule { pending.remove(key)?.let(send) }
    }
}
