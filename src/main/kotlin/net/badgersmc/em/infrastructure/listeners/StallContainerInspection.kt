package net.badgersmc.em.infrastructure.listeners

import net.badgersmc.em.application.StallAccessIndex
import net.badgersmc.em.interaction.MarketText
import net.badgersmc.nexus.annotations.Component
import net.kyori.adventure.text.Component as Text
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.block.Container
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryCreativeEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.plugin.Plugin

@Component
@net.badgersmc.nexus.paper.listeners.Listener
class StallContainerInspection(
    private val index: StallAccessIndex,
    private val regions: StallAccessRegions,
    private val plugin: Plugin,
) : Listener {
    fun inspect(player: Player, stallId: String, x: Int, y: Int, z: Int) {
        if (!canInspect(player)) {
            player.sendMessage(Text.text("You do not have permission to inspect stalls.", MarketText.error))
            return
        }
        if (inspectionHandlers.any { handlers -> handlers.registeredListeners.none { it.listener === this } }) {
            player.sendMessage(Text.text("The read-only stall preview is unavailable.", MarketText.error))
            return
        }
        val stall = index.cached(stallId)
        if (stall == null || !index.isFresh(stallId)) {
            player.sendMessage(Text.text("That stall is unavailable.", MarketText.error))
            return
        }
        val world = plugin.server.getWorld(stall.world)
        if (world == null || y !in world.minHeight until world.maxHeight || !world.isChunkLoaded(x shr 4, z shr 4)) {
            player.sendMessage(Text.text("Those coordinates are outside the loaded stall world.", MarketText.error))
            return
        }
        val location = Location(world, x.toDouble(), y.toDouble(), z.toDouble())
        if (regions.at(location).singleOrNull()?.id != stall.id) {
            player.sendMessage(Text.text("That block must belong to the specified stall only.", MarketText.error))
            return
        }
        val block = location.block
        val material = block.type
        val container = if (material in inspectableMaterials) block.state as? Container else null
        if (container == null) {
            player.sendMessage(Text.text("Choose a chest or barrel inside the stall.", MarketText.error))
            return
        }

        // A placed block's snapshot contains one block's inventory, including for a double chest.
        val snapshot = container.snapshotInventory
        val preview = Preview(plugin, snapshot.size, stallId)
        preview.inventory.contents = snapshot.contents.map { it?.clone() }.toTypedArray()
        if (player.openInventory(preview.inventory)?.topInventory?.holder !== preview) return

        plugin.logger.info(
            "Stall inspection player=${player.name} uuid=${player.uniqueId} stall=${stall.id.value} " +
                "world=${world.name} x=$x y=$y z=$z block=${material.key}",
        )
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    fun onClick(event: InventoryClickEvent) {
        if (event.view.topInventory.holder is Preview ||
            (event is InventoryCreativeEvent && event.whoClicked.openInventory.topInventory.holder is Preview)
        ) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    fun onDrag(event: InventoryDragEvent) {
        if (event.view.topInventory.holder is Preview) event.isCancelled = true
    }

    private class Preview(plugin: Plugin, size: Int, stallId: String) : InventoryHolder {
        private val backing = plugin.server.createInventory(this, size, Text.text("Stall $stallId • Read-only"))
        override fun getInventory(): Inventory = backing
    }

    companion object {
        private val inspectionHandlers = listOf(InventoryClickEvent.getHandlerList(), InventoryDragEvent.getHandlerList())
        private val inspectableMaterials = setOf(Material.CHEST, Material.TRAPPED_CHEST, Material.BARREL)

        internal fun canInspect(player: Player): Boolean =
            player.hasPermission("enthusiamarket.staff.inspect") ||
                player.hasPermission("enthusiamarket.admin") ||
                player.hasPermission("enthusiastaff.identity.helper") ||
                player.hasPermission("enthusiastaff.rank.helper")
    }
}
