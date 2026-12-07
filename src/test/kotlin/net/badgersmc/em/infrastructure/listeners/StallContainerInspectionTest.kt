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
import net.kyori.adventure.text.Component
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Server
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.Container
import org.bukkit.entity.Player
import org.bukkit.event.EventPriority
import org.bukkit.event.HandlerList
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryCreativeEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.inventory.InventoryOpenEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.InventoryView
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin
import org.bukkit.plugin.RegisteredListener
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

    private fun inspect() = inspection.inspect(player, "stall24", -7, 64, 105)
}
