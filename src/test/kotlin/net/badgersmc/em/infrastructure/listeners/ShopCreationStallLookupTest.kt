package net.badgersmc.em.infrastructure.listeners

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import net.badgersmc.em.domain.shop.ShopRepository
import net.badgersmc.em.domain.stall.Stall
import net.badgersmc.em.domain.stall.StallId
import net.badgersmc.em.domain.stall.StallRepository
import net.kyori.adventure.text.Component
import org.bukkit.Location
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.Container
import org.bukkit.block.data.type.WallSign
import org.bukkit.entity.Player
import org.bukkit.event.block.SignChangeEvent
import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertSame

class ShopCreationStallLookupTest {
    private val stalls = mockk<StallRepository> {
        every { findByRegion(any(), any()) } returns null
    }
    private val stall = mockk<Stall>()

    @Test
    fun `sign and container in separate air regions resolve to the same registered stall`() {
        every { stalls.findByRegion("world", "stall4") } returns stall

        assertSame(stall, resolveShopCreationStall("world", sequenceOf("stall4__air_0002", "market"), stalls))
        assertSame(stall, resolveShopCreationStall("world", sequenceOf("stall4__air_0003", "market"), stalls))
    }

    @Test
    fun `approved floor and interior pieces resolve to the same registered stall`() {
        every { stalls.findByRegion("world", "stall29") } returns stall

        assertSame(stall, resolveShopCreationStall("world", sequenceOf("stall29__floor_0000", "market"), stalls))
        assertSame(stall, resolveShopCreationStall("world", sequenceOf("stall29__air_0003", "market"), stalls))
        assertNull(resolveShopCreationStall("world", sequenceOf("stall99__floor_0000", "market"), stalls))
        assertNull(resolveShopCreationStall("other_world", sequenceOf("stall29__floor_0000", "market"), stalls))
        assertNull(resolveShopCreationStall("world", sequenceOf("market"), stalls))
    }

    @Test
    fun `standalone stall and unregistered regions keep their existing behavior`() {
        every { stalls.findByRegion("world", "stall51") } returns stall

        assertSame(stall, resolveShopCreationStall("world", sequenceOf("stall51", "market"), stalls))
        assertNull(resolveShopCreationStall("world", sequenceOf("stall4__air_0002", "market"), stalls))
        assertNull(resolveShopCreationStall("other_world", sequenceOf("stall51", "market"), stalls))
    }

    @Test
    fun `typed shop signs require their container in the same stall`() {
        val shops = mockk<ShopRepository>(relaxed = true)
        val signLocation = Location(null, 1.0, 64.0, 1.0)
        val chestLocation = Location(null, 1.0, 64.0, 2.0)
        val otherStall = mockk<Stall>()
        every { stall.id } returns StallId("stall4")
        every { otherStall.id } returns StallId("stall5")
        val event = mockk<SignChangeEvent>(relaxed = true)
        val sign = mockk<Block>()
        val chest = mockk<Block>()
        val wallSign = mockk<WallSign>()
        every { event.lines() } returns mutableListOf(Component.text("[SELL]"))
        every { event.player.hasPermission("enthusiamarket.shop.create") } returns true
        every { event.block } returns sign
        every { sign.location } returns signLocation
        every { sign.blockData } returns wallSign
        every { wallSign.facing } returns BlockFace.NORTH
        every { sign.getRelative(BlockFace.SOUTH) } returns chest
        every { chest.state } returns mockk<Container>()
        every { chest.location } returns chestLocation
        val listener = object : SignPlaceListener(stalls, shops, mockk(), mockk(relaxed = true), mockk()) {
            override fun findStallAt(location: Location): Stall =
                if (location == signLocation) stall else otherStall

            override fun canManageStall(stall: Stall, player: Player): Boolean = true
        }

        listener.onSignPlace(event)

        verify { event.isCancelled = true }
        verify(exactly = 0) { shops.findBySign(any(), any(), any(), any()) }
    }
}
