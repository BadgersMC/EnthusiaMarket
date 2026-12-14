package net.badgersmc.em.infrastructure.listeners

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import net.badgersmc.em.application.StallAccessIndex
import net.badgersmc.em.domain.stall.OwnerRef
import net.badgersmc.em.domain.stall.RentTerms
import net.badgersmc.em.domain.stall.Stall
import net.badgersmc.em.domain.stall.StallId
import net.badgersmc.em.domain.stall.StallState
import net.enthusia.staff.paper.api.StaffSessionService
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.type.Door
import org.bukkit.block.data.type.Gate
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.block.Action
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.plugin.Plugin
import org.bukkit.plugin.RegisteredServiceProvider
import org.bukkit.plugin.ServicePriority
import java.time.Instant
import java.util.UUID
import java.util.logging.Logger
import kotlin.test.Test

class StallDoorPassageTest {
    private val player = mockk<Player>(relaxed = true)
    private val staff = mockk<Plugin>()
    private val plugin = mockk<Plugin>(relaxed = true)
    private val logger = mockk<Logger>(relaxed = true)
    private val index = mockk<StallAccessIndex>()
    private val regions = mockk<StallAccessRegions>()
    private val world = mockk<World>()
    private val block = mockk<Block>()
    private val door = mockk<Door>()
    private val event = mockk<PlayerInteractEvent>(relaxed = true)
    private val actor = UUID.randomUUID()
    private val stall = Stall(StallId("stall24"), "stall24", "market", StallState.OWNED,
        OwnerRef.solo(UUID.randomUUID()), Instant.EPOCH, 100, RentTerms.formula(1.0))
    private val doorLocation = Location(world, 10.0, 64.0, 10.0)
    private val destination = Location(world, 10.5, 64.0, 11.5, 10f, 20f)
    private var active = true
    private val passage = StallDoorPassage(index, regions, plugin)

    init {
        every { plugin.logger } returns logger
        every { world.name } returns "market"
        val provider = RegisteredServiceProvider(StaffSessionService::class.java,
            StaffSessionService { it == actor && active }, ServicePriority.Normal, staff)
        every { player.server.pluginManager.getPlugin("EnthusiaStaff") } returns staff
        every { staff.isEnabled } returns true
        every { player.server.servicesManager.getRegistrations(staff) } returns listOf(provider)
        every { player.uniqueId } returns actor
        every { player.location } returns Location(world, 10.5, 64.0, 9.5, 10f, 20f)
        every { player.isSneaking } returns true
        every { player.teleport(destination) } returns true
        every { player.collidesAt(destination) } returns false
        every { event.player } returns player
        every { event.action } returns Action.LEFT_CLICK_BLOCK
        every { event.hand } returns EquipmentSlot.HAND
        every { event.clickedBlock } returns block
        every { block.location } returns doorLocation
        every { block.blockData } returns door
        every { door.half } returns Bisected.Half.BOTTOM
        every { door.facing } returns BlockFace.NORTH
        every { door.isOpen } returns false
        every { regions.at(doorLocation) } returns listOf(stall)
        every { regions.at(destination) } returns listOf(stall)
        every { index.isFresh("stall24") } returns true
        every { world.isChunkLoaded(0, 0) } returns true
        every { world.getBlockAt(destination).type } returns Material.AIR
        every { world.getBlockAt(10, 63, 11).type } returns Material.STONE
    }

    @Test fun `active staff pass one closed stall door without opening or hitting it`() {
        passage.onDoorClick(event)
        verify { event.setUseInteractedBlock(Event.Result.DENY); event.setUseItemInHand(Event.Result.DENY) }
        verify(exactly = 1) { player.teleport(destination) }
        verify(exactly = 0) { door.isOpen = any(); block.blockData = any() }
        verify(exactly = 1) { logger.info(match<String> { it.contains("stall=stall24") }) }
    }

    @Test fun `off-duty players and normal right-clicks retain existing door behavior`() {
        active = false
        passage.onDoorClick(event)
        active = true
        every { event.action } returns Action.RIGHT_CLICK_BLOCK
        passage.onDoorClick(event)
        verify(exactly = 0) { player.teleport(any<Location>()); event.setUseInteractedBlock(any()) }
    }

    @Test fun `an upper door half still crosses at ground level`() {
        every { block.location } returns Location(world, 10.0, 65.0, 10.0)
        every { door.half } returns Bisected.Half.TOP
        passage.onDoorClick(event)
        verify(exactly = 1) { player.teleport(destination) }
    }

    @Test fun `a closed fence gate uses the same passage and a vetoed teleport is never audited`() {
        val gate = mockk<Gate>()
        every { block.blockData } returns gate
        every { gate.facing } returns BlockFace.NORTH
        every { gate.isOpen } returns false
        every { player.teleport(destination) } returns false
        passage.onDoorClick(event)
        verify(exactly = 1) { player.teleport(destination) }
        verify(exactly = 0) { logger.info(any<String>()); gate.isOpen = any() }
    }

    @Test fun `unsafe or unrelated destinations never permit passage`() {
        every { player.collidesAt(destination) } returns true
        passage.onDoorClick(event)
        every { player.collidesAt(destination) } returns false
        every { regions.at(destination) } returns listOf(stall.copy(id = StallId("stall25")))
        passage.onDoorClick(event)
        every { regions.at(destination) } returns listOf(stall)
        every { world.isChunkLoaded(0, 0) } returns false
        passage.onDoorClick(event)
        verify(exactly = 0) { player.teleport(any<Location>()) }
    }
}
