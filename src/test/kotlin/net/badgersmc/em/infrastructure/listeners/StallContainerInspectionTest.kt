package net.badgersmc.em.infrastructure.listeners

import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import net.badgersmc.em.application.StallAccessIndex
import net.badgersmc.em.application.StallAccessSettingsService
import net.badgersmc.em.domain.stall.OwnerRef
import net.badgersmc.em.domain.stall.RentTerms
import net.badgersmc.em.domain.stall.Stall
import net.badgersmc.em.domain.stall.StallId
import net.badgersmc.em.domain.stall.StallState
import net.enthusia.staff.paper.api.StaffSessionService
import net.kyori.adventure.text.Component
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Server
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.Container
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.EventPriority
import org.bukkit.event.HandlerList
import org.bukkit.event.block.Action
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryCreativeEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.inventory.InventoryOpenEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.InventoryView
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin
import org.bukkit.plugin.RegisteredListener
import org.bukkit.plugin.RegisteredServiceProvider
import org.bukkit.plugin.ServicePriority
import java.time.Instant
import java.util.UUID
import java.util.logging.Logger
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals

class StallContainerInspectionTest {
    private val index = mockk<StallAccessIndex>()
    private val regions = mockk<StallAccessRegions>()
    private val plugin = mockk<Plugin>()
    private val server = mockk<Server>()
    private val logger = mockk<Logger>(relaxed = true)
    private val world = mockk<World>()
    private val player = mockk<Player>(relaxed = true)
    private val block = mockk<Block>()
    private val container = mockk<Container>()
    private val snapshot = mockk<Inventory>()
    private val preview = mockk<Inventory>(relaxed = true)
    private val view = mockk<InventoryView>()
    private val actorId = UUID.randomUUID()
    private val stall = Stall(StallId("stall24"), "stall24", "market", StallState.OWNED,
        OwnerRef.solo(UUID.randomUUID()), Instant.EPOCH, 100, RentTerms.formula(1.0))
    private val location = Location(world, -7.0, 64.0, 105.0)
    private val inspection = StallContainerInspection(index, regions, plugin)
    private val registration = RegisteredListener(inspection, { _, _ -> }, EventPriority.HIGHEST, plugin, false)

    @BeforeTest fun registerPreviewProtection() {
        InventoryClickEvent.getHandlerList().register(registration)
        InventoryDragEvent.getHandlerList().register(registration)
    }

    @AfterTest fun unregisterPreviewProtection() {
        HandlerList.unregisterAll(inspection)
    }

    init {
        every { plugin.server } returns server
        every { plugin.logger } returns logger
        every { server.getWorld("market") } returns world
        every { world.name } returns "market"
        every { world.minHeight } returns -64
        every { world.maxHeight } returns 320
        every { world.isChunkLoaded(-1, 6) } returns true
        every { world.getBlockAt(location) } returns block
        every { index.cached("stall24") } returns stall
        every { index.isFresh("stall24") } returns true
        every { regions.at(location) } returns listOf(stall)
        every { block.type } returns Material.BARREL
        every { block.state } returns container
        every { container.snapshotInventory } returns snapshot
        every { snapshot.size } returns 27
        every { snapshot.contents } returns arrayOfNulls(27)
        every { player.hasPermission(any<String>()) } returns false
        every { player.name } returns "MarketHelper"
        every { player.uniqueId } returns actorId
        every { server.createInventory(any<InventoryHolder>(), 27, any<Component>()) } answers {
            val holder = firstArg<InventoryHolder>()
            every { preview.holder } returns holder
            preview
        }
        every { view.topInventory } returns preview
        every { player.openInventory(preview) } returns view
    }

    @Test fun `blacklisted helper opens an independent barrel snapshot and is audited`() {
        every { player.hasPermission("enthusiastaff.identity.helper") } returns true
        val access = mockk<StallAccessSettingsService>()
        every { access.allows("stall24", actorId, any()) } returns false
        val realInventory = mockk<Inventory>()
        every { realInventory.holder } returns container
        every { container.location } returns location
        val realOpen = mockk<InventoryOpenEvent>(relaxed = true)
        every { realOpen.player } returns player
        every { realOpen.inventory } returns realInventory
        StallAccessListener(regions, access).onOpen(realOpen)
        verify { realOpen.isCancelled = true }

        val liveItem = mockk<ItemStack>()
        val copy = mockk<ItemStack>()
        every { liveItem.clone() } returns copy
        every { snapshot.contents } returns Array<ItemStack?>(27) { if (it == 9) liveItem else null }
        val captured = slot<Array<ItemStack?>>()
        every { preview.contents = capture(captured) } returns Unit

        inspect()

        assertContentEquals(Array<ItemStack?>(27) { if (it == 9) copy else null }, captured.captured)
        verify(exactly = 0) { container.inventory }
        verify(exactly = 1) {
            logger.info("Stall inspection player=MarketHelper uuid=$actorId stall=stall24 world=market x=-7 y=64 z=105 block=minecraft:barrel")
        }
    }

    @Test fun `dedicated permission opens chest previews and freezes both inventory panes`() {
        every { player.hasPermission("enthusiamarket.staff.inspect") } returns true
        every { block.type } returns Material.CHEST
        inspect()
        verify { player.openInventory(preview) }

        val click = mockk<InventoryClickEvent>(relaxed = true)
        every { click.view } returns view
        inspection.onClick(click)
        verify { click.isCancelled = true }

        val drag = mockk<InventoryDragEvent>(relaxed = true)
        every { drag.view } returns view
        inspection.onDrag(drag)
        verify { drag.isCancelled = true }

        val normal = mockk<InventoryView>(relaxed = true)
        val creative = mockk<InventoryCreativeEvent>(relaxed = true)
        every { creative.view } returns normal
        every { creative.whoClicked.openInventory } returns view
        inspection.onClick(creative)
        verify { creative.isCancelled = true }

        every { click.view } returns normal
        inspection.onClick(click)
        verify(exactly = 1) { click.isCancelled = true }
    }

    @Test fun `ordinary players are rejected before a world or stall lookup`() {
        inspect()
        verify(exactly = 0) { index.cached(any()); plugin.server; logger.info(any<String>()) }
    }

    @Test fun `inspection rejects out of stall and overlapping blocks before reading contents`() {
        every { player.hasPermission("enthusiastaff.rank.helper") } returns true
        every { regions.at(location) } returns emptyList()
        inspect()
        every { regions.at(location) } returns listOf(stall, stall.copy(id = StallId("stall25")))
        inspect()
        verify(exactly = 0) { world.getBlockAt(any<Location>()); logger.info(any<String>()) }
    }

    @Test fun `inspection does not access unloaded chunks or open other container types`() {
        every { player.hasPermission("enthusiamarket.staff.inspect") } returns true
        every { world.isChunkLoaded(-1, 6) } returns false
        inspect()
        verify(exactly = 0) { world.getBlockAt(any<Location>()) }
        every { world.isChunkLoaded(-1, 6) } returns true
        every { block.type } returns Material.HOPPER
        inspect()
        verify(exactly = 0) { block.state; player.openInventory(any<Inventory>()); logger.info(any<String>()) }
    }

    @Test fun `a cancelled inventory open is not logged as an inspection`() {
        every { player.hasPermission("enthusiamarket.staff.inspect") } returns true
        every { player.openInventory(preview) } returns null
        inspect()
        verify(exactly = 0) { logger.info(any<String>()) }
    }

    @Test fun `inspection fails closed if inventory protection cannot register`() {
        every { player.hasPermission("enthusiamarket.admin") } returns true
        InventoryDragEvent.getHandlerList().unregister(registration)
        inspect()
        verify(exactly = 0) { index.cached(any()); player.openInventory(any<Inventory>()); logger.info(any<String>()) }
    }

    @Test fun `helper toggles click inspection and ordinary click returns when switched off`() {
        every { player.hasPermission("enthusiastaff.identity.helper") } returns true
        every { player.server.pluginManager.getPlugin("EnthusiaStaff") } returns null
        val click = blockClick()
        inspection.onContainerInteract(click)
        verify(exactly = 0) { click.setUseInteractedBlock(any()); player.openInventory(any<Inventory>()) }

        inspection.toggle(player)
        inspection.onContainerInteract(blockClick(EquipmentSlot.OFF_HAND))
        verify(exactly = 0) { player.openInventory(any<Inventory>()) }
        inspection.onContainerInteract(click)
        verify(exactly = 1) { click.setUseInteractedBlock(Event.Result.DENY) }
        verify(exactly = 1) { click.setUseItemInHand(Event.Result.DENY) }
        verify(exactly = 1) { player.openInventory(preview); logger.info(any<String>()) }
        verify(exactly = 0) { container.inventory }

        every { block.type } returns Material.CHEST
        inspection.onContainerInteract(blockClick())
        verify(exactly = 2) { player.openInventory(preview); logger.info(any<String>()) }

        inspection.toggle(player)
        inspection.onContainerInteract(click)
        verify(exactly = 1) { click.setUseInteractedBlock(Event.Result.DENY) }
        verify(exactly = 2) { player.openInventory(preview) }
    }

    @Test fun `active staff can inspect and losing the session removes click inspection`() {
        var active = true
        val staff = mockk<Plugin>()
        val provider = RegisteredServiceProvider(StaffSessionService::class.java,
            StaffSessionService { it == actorId && active }, ServicePriority.Normal, staff)
        every { staff.isEnabled } returns true
        every { player.server.pluginManager.getPlugin("EnthusiaStaff") } returns staff
        every { player.server.servicesManager.getRegistrations(staff) } returns listOf(provider)
        inspection.toggle(player)
        inspection.onContainerInteract(blockClick())
        active = false
        inspection.onContainerInteract(blockClick())
        active = true
        inspection.onContainerInteract(blockClick())
        verify(exactly = 1) { player.openInventory(preview); logger.info(any<String>()) }
    }

    @Test fun `click inspection cannot be enabled by ordinary players and clears on quit`() {
        every { player.server.pluginManager.getPlugin("EnthusiaStaff") } returns null
        inspection.toggle(player)
        inspection.onContainerInteract(blockClick())
        every { player.hasPermission("enthusiastaff.rank.helper") } returns true
        inspection.toggle(player)
        val quit = mockk<PlayerQuitEvent>()
        every { quit.player } returns player
        inspection.onQuit(quit)
        inspection.onContainerInteract(blockClick())
        verify(exactly = 0) { player.openInventory(any<Inventory>()); logger.info(any<String>()) }
    }

    @Test fun `click inspection skips outside and refuses overlapping stalls`() {
        every { player.hasPermission("enthusiastaff.rank.helper") } returns true
        inspection.toggle(player)
        val click = blockClick()
        every { regions.at(location) } returns emptyList()
        inspection.onContainerInteract(click)
        verify(exactly = 0) { click.setUseInteractedBlock(any()) }
        every { regions.at(location) } returns listOf(stall, stall.copy(id = StallId("stall25")))
        inspection.onContainerInteract(click)
        verify { click.setUseInteractedBlock(Event.Result.DENY) }
        verify(exactly = 0) { container.snapshotInventory; logger.info(any<String>()) }
    }

    @Test fun `active staff can inspect a barrel with a tagged Staff Mode tool`() {
        val staff = mockk<Plugin>()
        val provider = RegisteredServiceProvider(StaffSessionService::class.java,
            StaffSessionService { it == actorId }, ServicePriority.Normal, staff)
        every { staff.isEnabled } returns true
        every { player.server.pluginManager.getPlugin("EnthusiaStaff") } returns staff
        every { player.server.servicesManager.getRegistrations(staff) } returns listOf(provider)
        inspection.toggle(player)
        val click = blockClick()
        val item = mockk<ItemStack>(relaxed = true)
        val key = requireNotNull(org.bukkit.NamespacedKey.fromString("enthusiastaff:staff_tool"))
        every { item.itemMeta.persistentDataContainer.has(key, org.bukkit.persistence.PersistentDataType.STRING) } returns true
        every { click.item } returns item
        inspection.onContainerInteract(click)
        verify(exactly = 1) { click.setUseInteractedBlock(Event.Result.DENY); player.openInventory(preview); logger.info(any<String>()) }
        verify(exactly = 0) { container.inventory }
    }

    @Test fun `helper can list a barrel without line of sight and exclude an overlapping stall`() {
        every { player.hasPermission("enthusiastaff.rank.helper") } returns true
        val chunk = mockk<org.bukkit.Chunk>()
        every { chunk.x } returns -1
        every { chunk.z } returns 6
        every { world.loadedChunks } returns arrayOf(chunk)
        every { regions.inspectionBounds(world, stall) } returns listOf(
            net.badgersmc.em.domain.ports.RegionProvider.RegionBounds(-12, 62, 101, -4, 68, 108),
        )
        val barrel = mockk<org.bukkit.block.BlockState>()
        every { barrel.type } returns Material.BARREL
        every { barrel.x } returns -7
        every { barrel.y } returns 64
        every { barrel.z } returns 105
        every { barrel.location } returns location
        val overlap = mockk<org.bukkit.block.BlockState>()
        val overlapLocation = Location(world, -6.0, 64.0, 105.0)
        every { overlap.type } returns Material.CHEST
        every { overlap.x } returns -6
        every { overlap.y } returns 64
        every { overlap.z } returns 105
        every { overlap.location } returns overlapLocation
        every { regions.at(overlapLocation) } returns listOf(stall, stall.copy(id = StallId("stall25")))
        every { chunk.getTileEntities(false) } returns arrayOf(barrel, overlap)
        val messages = mutableListOf<Component>()
        every { player.sendMessage(capture(messages)) } returns Unit

        inspection.listContainers(player, "stall24")

        kotlin.test.assertEquals(listOf(net.kyori.adventure.text.event.ClickEvent.runCommand("/stallaccess inspect stall24 -7 64 105")),
            messages.mapNotNull { it.clickEvent() })
        verify(exactly = 0) { player.openInventory(any<Inventory>()); container.snapshotInventory }
    }

    private fun blockClick(hand: EquipmentSlot = EquipmentSlot.HAND): PlayerInteractEvent = mockk(relaxed = true) {
        every { action } returns Action.RIGHT_CLICK_BLOCK
        every { player } returns this@StallContainerInspectionTest.player
        every { getHand() } returns hand
        every { clickedBlock } returns block
        every { item } returns null
        every { block.location } returns location
    }

    private fun inspect() = inspection.inspect(player, "stall24", -7, 64, 105)
}
