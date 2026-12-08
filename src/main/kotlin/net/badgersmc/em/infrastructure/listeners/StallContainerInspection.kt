package net.badgersmc.em.infrastructure.listeners

import net.badgersmc.em.application.StallAccessIndex
import net.badgersmc.em.infrastructure.staff.StaffSessionAccess
import net.badgersmc.em.interaction.MarketText
import net.badgersmc.nexus.annotations.Component
import net.kyori.adventure.text.Component as Text
import net.kyori.adventure.text.event.ClickEvent
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.block.Block
import org.bukkit.block.BlockState
import org.bukkit.block.Container
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryCreativeEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin
import java.util.UUID

@Component
@net.badgersmc.nexus.paper.listeners.Listener
class StallContainerInspection(
    private val index: StallAccessIndex,
    private val regions: StallAccessRegions,
    private val plugin: Plugin,
) : Listener {
    private val clickInspection = mutableSetOf<UUID>()

    fun toggle(player: Player) {
        if (clickInspection.remove(player.uniqueId)) {
            player.sendMessage(Text.text("Stall inspection mode is off.", MarketText.cream))
            return
        }
        if (!mayUseClickInspection(player)) {
            player.sendMessage(Text.text("Stall inspection mode requires Staff Mode or Helper rank.", MarketText.error))
            return
        }
        clickInspection.add(player.uniqueId)
        player.sendMessage(Text.text("Stall inspection mode is on. Right-click a stall chest or barrel with an empty hand or a regular item.", MarketText.sage))
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    fun onContainerInteract(event: PlayerInteractEvent) {
        if (event.action != Action.RIGHT_CLICK_BLOCK || event.player.uniqueId !in clickInspection) return
        val player = event.player
        if (!mayUseClickInspection(player)) {
            clickInspection.remove(player.uniqueId)
            return
        }
        val block = event.clickedBlock ?: return
        if (block.type !in inspectableMaterials) return
        // Staff's tool dispatcher owns tagged items, even on a cancelled click.
        if (event.item?.itemMeta?.persistentDataContainer?.has(staffToolKey, PersistentDataType.STRING) == true) return
        val location = block.location
        val stalls = regions.at(location)
        if (stalls.isEmpty()) return
        event.setUseInteractedBlock(Event.Result.DENY)
        event.setUseItemInHand(Event.Result.DENY)
        if (event.hand != EquipmentSlot.HAND) return
        val stall = stalls.singleOrNull()
        if (stall == null || !index.isFresh(stall.id.value)) {
            player.sendMessage(Text.text("The container must belong to one available stall.", MarketText.error))
            return
        }
        if (previewAvailable(player)) openPreview(player, stall.id.value, block, location)
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        clickInspection.remove(event.player.uniqueId)
    }

    private fun mayUseClickInspection(player: Player): Boolean = isHelper(player) || StaffSessionAccess.isActive(player)

    fun listContainers(player: Player, stallId: String, page: Int = 1) {
        if (!canInspect(player)) {
            player.sendMessage(Text.text("You do not have permission to inspect stalls.", MarketText.error))
            return
        }
        val stall = index.cached(stallId)?.takeIf { index.isFresh(stallId) }
        val world = stall?.let { plugin.server.getWorld(it.world) }
        if (stall == null || world == null || !safeStallId.matches(stall.id.value)) {
            player.sendMessage(Text.text("That stall is unavailable.", MarketText.error))
            return
        }
        val bounds = regions.inspectionBounds(world, stall)
        val containers = world.loadedChunks.asSequence()
            .filter { chunk -> bounds.any { chunk.x in (it.minX shr 4)..(it.maxX shr 4) && chunk.z in (it.minZ shr 4)..(it.maxZ shr 4) } }
            .flatMap { it.getTileEntities(false).asSequence() }
            .filter { block -> block.type in inspectableMaterials && bounds.any {
                block.x in it.minX..it.maxX && block.y in it.minY..it.maxY && block.z in it.minZ..it.maxZ
            } }
            .filter { regions.at(it.location).singleOrNull()?.id == stall.id }
            .sortedWith(compareBy(BlockState::getY, BlockState::getX, BlockState::getZ)).toList()
        val pages = containers.chunked(PAGE_SIZE)
        if (pages.isEmpty()) {
            player.sendMessage(Text.text("No loaded chests or barrels found in ${stall.id.value}.", MarketText.cream))
            return
        }
        val current = page.coerceIn(1, pages.size)
        player.sendMessage(Text.text("${stall.id.value} containers • $current/${pages.size}", MarketText.gold))
        for (block in pages[current - 1]) {
            val label = if (block.type == Material.BARREL) "Barrel" else "Chest"
            player.sendMessage(Text.text("$label at ${block.x}, ${block.y}, ${block.z} • Inspect", MarketText.cream)
                .clickEvent(ClickEvent.runCommand("/stallaccess inspect ${stall.id.value} ${block.x} ${block.y} ${block.z}")))
        }
        if (current > 1) player.sendMessage(pageLink("Previous page", stall.id.value, current - 1))
        if (current < pages.size) player.sendMessage(pageLink("Next page", stall.id.value, current + 1))
    }

    private fun pageLink(label: String, stallId: String, page: Int): Text = Text.text(label, MarketText.gold)
        .clickEvent(ClickEvent.runCommand("/stallaccess containers page $stallId $page"))

    fun inspect(player: Player, stallId: String, x: Int, y: Int, z: Int) {
        if (!canInspect(player)) {
            player.sendMessage(Text.text("You do not have permission to inspect stalls.", MarketText.error))
            return
        }
        if (!previewAvailable(player)) return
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
        openPreview(player, stall.id.value, location.block, location)
    }

    private fun previewAvailable(player: Player): Boolean {
        if (inspectionHandlers.all { handlers -> handlers.registeredListeners.any { it.listener === this } }) return true
        player.sendMessage(Text.text("The read-only stall preview is unavailable.", MarketText.error))
        return false
    }

    private fun openPreview(player: Player, stallId: String, block: Block, location: Location) {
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
            "Stall inspection player=${player.name} uuid=${player.uniqueId} stall=$stallId " +
                "world=${location.world?.name} x=${location.blockX} y=${location.blockY} z=${location.blockZ} block=${material.key}",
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
        private const val PAGE_SIZE = 8
        private val safeStallId = Regex("[A-Za-z0-9_.-]+")
        private val staffToolKey = NamespacedKey.fromString("enthusiastaff:staff_tool")!!
        private val inspectableMaterials = setOf(Material.CHEST, Material.TRAPPED_CHEST, Material.BARREL)

        internal fun canInspect(player: Player): Boolean =
            player.hasPermission("enthusiamarket.staff.inspect") ||
                player.hasPermission("enthusiamarket.admin") || isHelper(player) || StaffSessionAccess.isActive(player)

        private fun isHelper(player: Player): Boolean =
            player.hasPermission("enthusiastaff.identity.helper") ||
                player.hasPermission("enthusiastaff.rank.helper")
    }
}
