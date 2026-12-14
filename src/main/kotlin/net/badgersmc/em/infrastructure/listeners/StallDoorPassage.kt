package net.badgersmc.em.infrastructure.listeners

import net.badgersmc.em.application.StallAccessIndex
import net.badgersmc.em.infrastructure.staff.StaffSessionAccess
import net.badgersmc.em.interaction.MarketText
import net.badgersmc.nexus.annotations.Component
import net.kyori.adventure.text.Component as Text
import org.bukkit.Location
import org.bukkit.block.BlockFace
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.type.Door
import org.bukkit.block.data.type.Gate
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.plugin.Plugin
import kotlin.math.abs

/** Crosses a single closed Market doorway without opening the block or dispatching a staff tool. */
@Component
@net.badgersmc.nexus.paper.listeners.Listener
class StallDoorPassage(
    private val index: StallAccessIndex,
    private val regions: StallAccessRegions,
    private val plugin: Plugin,
) : Listener {
    @EventHandler(priority = EventPriority.HIGHEST)
    fun onDoorClick(event: PlayerInteractEvent) {
        if (event.action != Action.LEFT_CLICK_BLOCK || event.hand != EquipmentSlot.HAND) return
        val player = event.player
        if (!player.isSneaking || player.isInsideVehicle) return
        val block = event.clickedBlock ?: return
        val bottom = block.location.clone()
        val facing = when (val data = block.blockData) {
            is Door -> {
                if (data.isOpen) return
                if (data.half == Bisected.Half.TOP) bottom.subtract(0.0, 1.0, 0.0)
                data.facing
            }
            is Gate -> if (data.isOpen) return else data.facing
            else -> return
        }
        if (!StaffSessionAccess.isActive(player)) return
        val stall = regions.at(bottom).singleOrNull() ?: return
        event.setUseInteractedBlock(Event.Result.DENY)
        event.setUseItemInHand(Event.Result.DENY)
        val stallId = stall.id.value
        val destination = oppositeSide(player.location, bottom, facing)
        if (!index.isFresh(stallId) || destination == null || !canLand(player, destination, stallId)) {
            player.sendMessage(Text.text("Stand directly beside the stall door with a clear space across it.", MarketText.error))
            return
        }
        // Allow the normal teleport event and region checks to veto entry.
        if (player.teleport(destination)) {
            plugin.logger.info("Staff stall door passage player=${player.name} uuid=${player.uniqueId} stall=$stallId " +
                "world=${bottom.world?.name} x=${bottom.blockX} y=${bottom.blockY} z=${bottom.blockZ}")
        }
    }

    private fun oppositeSide(from: Location, bottom: Location, facing: BlockFace): Location? {
        if (from.world != bottom.world || from.blockY != bottom.blockY) return null
        val dx = from.blockX - bottom.blockX
        val dz = from.blockZ - bottom.blockZ
        if (abs(dx) + abs(dz) != 1 || abs(dx * facing.modX + dz * facing.modZ) != 1) return null
        return Location(bottom.world, bottom.blockX + 0.5 - dx, bottom.blockY.toDouble(), bottom.blockZ + 0.5 - dz,
            from.yaw, from.pitch)
    }

    private fun canLand(player: Player, destination: Location, stallId: String): Boolean {
        val world = destination.world ?: return false
        val x = destination.blockX
        val y = destination.blockY
        val z = destination.blockZ
        if (!world.isChunkLoaded(x shr 4, z shr 4) || regions.at(destination).any { it.id.value != stallId }) return false
        return destination.block.type.isAir && world.getBlockAt(x, y - 1, z).type.isSolid &&
            !player.collidesAt(destination)
    }
}
