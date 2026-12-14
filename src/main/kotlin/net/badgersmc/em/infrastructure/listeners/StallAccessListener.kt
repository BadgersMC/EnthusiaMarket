package net.badgersmc.em.infrastructure.listeners

import net.badgersmc.em.application.StallAccessSettingsService
import net.badgersmc.em.domain.stall.Stall
import net.badgersmc.em.domain.stall.StallCapability
import net.badgersmc.em.infrastructure.staff.StaffSessionAccess
import net.badgersmc.nexus.annotations.Component
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.entity.FishHook
import org.bukkit.entity.Item
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityPickupItemEvent
import org.bukkit.event.entity.ItemMergeEvent
import org.bukkit.event.entity.ProjectileHitEvent
import org.bukkit.event.inventory.InventoryOpenEvent
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerFishEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerTeleportEvent

@Component
@net.badgersmc.nexus.paper.listeners.Listener
class StallAccessListener(private val regions: StallAccessRegions, private val access: StallAccessSettingsService) : Listener {
    private val personalDrops = StallPersonalDrops(regions, access)

    fun allowed(player: Player, location: Location, capability: StallCapability): Boolean =
        allowedAt(player, capability) { regions.at(location) }

    private inline fun allowedAt(player: Player, capability: StallCapability, stalls: () -> List<Stall>): Boolean {
        if (player.hasPermission(ADMIN)) return true
        val actor = player.uniqueId
        return stalls().all { stall ->
            val id = stall.id.value
            val entryAllowed = access.allows(id, actor, StallCapability.ENTRY)
            if (capability == StallCapability.ENTRY) {
                entryAllowed || (access.hasConfirmedEntryBlacklist(id, actor) && StaffSessionAccess.isActive(player))
            } else {
                entryAllowed && access.allows(id, actor, capability)
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onMove(event: PlayerMoveEvent) {
        if (allowed(event.player, event.from, StallCapability.ENTRY) &&
            !allowed(event.player, event.to, StallCapability.ENTRY)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onTeleport(event: PlayerTeleportEvent) {
        if (!allowed(event.player, event.to, StallCapability.ENTRY)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onDrop(event: PlayerDropItemEvent) {
        val stalls = regions.at(event.itemDrop.location)
        val stall = stalls.singleOrNull() ?: return
        if (event.player.hasPermission(ADMIN) || access.hasBlockedEffect(event.player, stalls)) return
        personalDrops.record(event.player, event.itemDrop, stall)
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onMerge(event: ItemMergeEvent) {
        if (personalDrops.mustSeparate(event.entity, event.target)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onAcceptedMerge(event: ItemMergeEvent) {
        // Even if another listener allowed a mixed merge, neither side may inherit an exception.
        personalDrops.forgetMixed(event.entity, event.target)
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onPickup(event: EntityPickupItemEvent) {
        val player = event.entity as? Player ?: return
        if (!mayTakeItem(player, event.item)) event.isCancelled = true
    }

    // A ground item is subject to the same policy whether picked up or moved by a fishing hook.
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onHookContact(event: ProjectileHitEvent) {
        val hook = event.entity as? FishHook ?: return
        val item = event.hitEntity as? Item ?: return
        if (!mayTakeItem(hook.shooter as? Player, item)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onFish(event: PlayerFishEvent) {
        // Recheck current policy and ownership. Generated fishing loot is not an existing ground item.
        if (event.state != PlayerFishEvent.State.CAUGHT_ENTITY) return
        val item = event.caught as? Item ?: return
        if (!mayTakeItem(event.player, item)) event.isCancelled = true
    }

    private fun mayTakeItem(player: Player?, item: Item): Boolean {
        val stalls = regions.at(item.location)
        if (stalls.isEmpty()) return true
        if (player == null || access.hasBlockedEffect(player, stalls)) return false
        return allowedAt(player, StallCapability.ITEM_PICKUP) { stalls } ||
            personalDrops.mayReclaim(player, item, stalls.singleOrNull())
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onInteract(event: PlayerInteractEvent) {
        val block = event.clickedBlock ?: return
        val capability = capability(block.type) ?: return
        if (!allowed(event.player, block.location, capability)) {
            event.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY)
            event.setUseItemInHand(org.bukkit.event.Event.Result.DENY)
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onOpen(event: InventoryOpenEvent) {
        val player = event.player as? Player ?: return
        if (!inventoryAllowed(player, event.inventory, StallCapability.CHESTS)) { event.isCancelled = true; return }
        val location = event.inventory.location ?: return
        if (!workstationAllowed(player, event.inventory, location)) event.isCancelled = true
    }

    private fun workstationAllowed(player: Player, inventory: org.bukkit.inventory.Inventory, location: Location): Boolean {
        val capability = workstation(inventory.type) ?: return true
        return allowed(player, location, capability)
    }

    private fun workstation(type: org.bukkit.event.inventory.InventoryType): StallCapability? = when (type) {
            org.bukkit.event.inventory.InventoryType.ANVIL -> StallCapability.ANVIL
            org.bukkit.event.inventory.InventoryType.LECTERN -> StallCapability.LECTERN
            else -> null
        }

    private fun inventoryAllowed(player: Player, inventory: org.bukkit.inventory.Inventory, capability: StallCapability): Boolean =
        containerLocations(inventory).all { allowed(player, it, capability) }

    private fun containerLocations(inventory: org.bukkit.inventory.Inventory): List<Location> {
        val holder = inventory.holder
        return when (holder) {
            is org.bukkit.block.DoubleChest -> listOfNotNull(
                (holder.leftSide as? org.bukkit.block.Container)?.location,
                (holder.rightSide as? org.bukkit.block.Container)?.location,
            )
            is org.bukkit.block.Container -> listOf(holder.location)
            else -> emptyList()
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onInventoryClick(event: org.bukkit.event.inventory.InventoryClickEvent) {
        val player = event.whoClicked as? Player ?: return
        if (!inventoryAllowed(player, event.view.topInventory, StallCapability.STOCK)) { event.isCancelled = true; return }
        val location = event.view.topInventory.location ?: return
        if (!allowed(player, location, StallCapability.ENTRY)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onInventoryDrag(event: org.bukkit.event.inventory.InventoryDragEvent) {
        val player = event.whoClicked as? Player ?: return
        if (!inventoryAllowed(player, event.view.topInventory, StallCapability.STOCK)) { event.isCancelled = true; return }
        val location = event.view.topInventory.location ?: return
        if (!allowed(player, location, StallCapability.ENTRY)) event.isCancelled = true
    }

    private fun capability(material: Material): StallCapability? = when {
        material.name.endsWith("ANVIL") -> StallCapability.ANVIL
        material == Material.LECTERN -> StallCapability.LECTERN
        else -> physicalUse(material)
    }

    private fun physicalUse(material: Material): StallCapability? = when {
        isDoor(material) -> StallCapability.DOORS
        material.name.endsWith("BUTTON") -> StallCapability.BUTTONS
        material == Material.LEVER -> StallCapability.LEVERS
        else -> null
    }

    private fun isDoor(material: Material): Boolean = material.name.endsWith("DOOR") || material.name.endsWith("FENCE_GATE")

    private companion object {
        const val ADMIN = "enthusiamarket.admin"
    }
}

private fun StallAccessSettingsService.hasBlockedEffect(player: Player, stalls: List<Stall>): Boolean {
    val blocked = stalls.flatMap { current(it).blockedEffects }.toSet()
    return player.activePotionEffects.any { it.type.name in blocked }
}
