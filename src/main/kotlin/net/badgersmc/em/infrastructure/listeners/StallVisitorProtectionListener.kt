package net.badgersmc.em.infrastructure.listeners

import io.papermc.paper.event.player.PlayerOpenSignEvent
import com.sk89q.worldedit.bukkit.BukkitAdapter
import com.sk89q.worldguard.WorldGuard
import net.badgersmc.em.domain.ports.GuildProvider
import net.badgersmc.em.domain.stall.GuildStallAccessRules
import net.badgersmc.em.domain.stall.Stall
import net.badgersmc.em.domain.stall.StallCapability
import net.badgersmc.em.domain.stall.StallRepository
import net.badgersmc.em.infrastructure.worldguard.StallRegionComponentId
import net.badgersmc.nexus.annotations.Component
import org.bukkit.Location
import org.bukkit.entity.Entity
import org.bukkit.entity.ItemFrame
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.SignChangeEvent
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.hanging.HangingBreakByEntityEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.event.player.PlayerTakeLecternBookEvent
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.block.Lectern

/** Public workstation use must not grant visitors decoration/book ownership. */
@net.badgersmc.nexus.paper.listeners.Listener
@Component
open class StallVisitorProtectionListener(
    private val stalls: StallRepository, private val guilds: GuildProvider,
    private val accessListener: StallAccessListener? = null,
    private val cachedRegions: StallAccessRegions? = null,
) : Listener {
    protected open fun mayModify(player: Player, location: Location): Boolean {
        if (player.hasPermission("enthusiamarket.admin")) return true
        // Ownership alone can be stale during a refresh or moderation lock.
        if (accessListener?.allowed(player, location, StallCapability.STOCK) == false) return false
        return locateStalls(location)?.all { it.canManage(player.uniqueId, guilds) } == true
    }

    private fun mayEditSign(player: Player, location: Location): Boolean {
        if (player.hasPermission("enthusiamarket.admin")) return true
        if (accessListener?.allowed(player, location, StallCapability.STOCK) == false) return false
        val actor = player.uniqueId
        return locateStalls(location)?.all {
            it.canManage(actor, guilds) ||
                GuildStallAccessRules.allows(it, actor, guilds, GuildProvider.GuildPermission.EDIT_SHOP_STOCK)
        } == true
    }

    private fun locateStalls(location: Location): List<Stall>? {
        cachedRegions?.let { return it.at(location) }
        val world = location.world ?: return null
        val manager = WorldGuard.getInstance().platform.regionContainer.get(BukkitAdapter.adapt(world)) ?: return emptyList()
        return manager.getApplicableRegions(BukkitAdapter.asBlockVector(location)).asSequence()
            .map { StallRegionComponentId.root(it.id) }
            .distinct()
            .mapNotNull { stalls.findByRegion(world.name, it) }
            .toList()
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onEntity(event: PlayerInteractEntityEvent) {
        when (val entity = event.rightClicked) {
            is ItemFrame -> if (!mayModifyFrame(event.player, entity)) event.isCancelled = true
            is org.bukkit.entity.ArmorStand -> if (!mayModify(event.player, entity.location)) event.isCancelled = true
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onOpenSign(event: PlayerOpenSignEvent) {
        if (!mayEditSign(event.player, event.sign.location)) event.isCancelled = true
    }

    // Run before Market's normal-priority sign registration handlers.
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    fun onCommitSign(event: SignChangeEvent) {
        if (!mayEditSign(event.player, event.block.location)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onFrameDamage(event: EntityDamageByEntityEvent) {
        val frame = event.entity as? ItemFrame ?: return
        val player = playerSource(event.damageSource.causingEntity) ?: playerSource(event.damager) ?: return
        if (!mayModifyFrame(player, frame)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onFrameBreak(event: HangingBreakByEntityEvent) {
        val frame = event.entity as? ItemFrame ?: return
        val player = playerSource(event.damageSource.causingEntity) ?: playerSource(event.remover) ?: return
        if (!mayModifyFrame(player, frame)) event.isCancelled = true
    }

    private fun mayModifyFrame(player: Player, frame: ItemFrame): Boolean {
        val position = frame.location
        if (!mayModify(player, position)) return false
        val face = frame.attachedFace
        val support = position.clone().add(face.modX.toDouble(), face.modY.toDouble(), face.modZ.toDouble())
        return mayModify(player, support)
    }

    private fun playerSource(entity: Entity?): Player? = when (entity) {
        is Player -> entity
        is Projectile -> entity.shooter as? Player
        else -> null
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onTakeBook(event: PlayerTakeLecternBookEvent) {
        if (!mayModify(event.player, event.lectern.location)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onLecternInventory(event: InventoryClickEvent) {
        val lectern = event.view.topInventory.holder as? Lectern ?: return
        val player = event.whoClicked as? Player ?: return
        if (!mayModify(player, lectern.location)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    fun onReadLectern(event: org.bukkit.event.player.PlayerInteractEvent) {
        if (!isMainHandBookRead(event)) return
        val lectern = event.clickedBlock?.state as? Lectern ?: return
        if (!mayUseReadCopy(event.player, lectern.location)) return
        // Open a copy of a written book; no lectern inventory is exposed to visitors.
        val book = writtenBook(lectern) ?: return
        event.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY)
        event.setUseItemInHand(org.bukkit.event.Event.Result.DENY)
        event.player.openBook(book.clone())
    }

    private fun mayUseReadCopy(player: Player, location: Location): Boolean = mayRead(player, location) && !mayModify(player, location)

    private fun mayRead(player: Player, location: Location): Boolean =
        accessListener?.allowed(player, location, net.badgersmc.em.domain.stall.StallCapability.LECTERN) != false

    private fun isMainHandBookRead(event: org.bukkit.event.player.PlayerInteractEvent): Boolean =
        event.action == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK && event.hand == org.bukkit.inventory.EquipmentSlot.HAND

    private fun writtenBook(lectern: Lectern): org.bukkit.inventory.ItemStack? =
        lectern.inventory.getItem(0)?.takeIf { it.type == org.bukkit.Material.WRITTEN_BOOK }
}
