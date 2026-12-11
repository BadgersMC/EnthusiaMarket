package net.badgersmc.em.infrastructure.listeners

import io.mockk.MockKAnnotations
import io.mockk.every
import io.mockk.impl.annotations.InjectMockKs
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.spyk
import io.mockk.unmockkObject
import net.badgersmc.em.application.ItemStackSerializer
import net.badgersmc.em.application.ShopSignRenderer
import net.badgersmc.em.config.EnthusiaMarketConfig
import net.badgersmc.em.domain.ports.GuildProvider
import net.badgersmc.em.domain.shop.Shop
import net.badgersmc.em.domain.shop.ShopRepository
import net.badgersmc.em.domain.stall.Stall
import net.badgersmc.em.domain.stall.StallId
import net.badgersmc.em.domain.stall.StallRepository
import net.badgersmc.nexus.i18n.LangService
import net.kyori.adventure.text.Component
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.Container
import org.bukkit.block.data.type.WallSign
import org.bukkit.event.block.SignChangeEvent
import org.bukkit.inventory.ItemStack
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class NewShopSearchDefaultTest {
    private val config = EnthusiaMarketConfig()
    private val stallRepository = mockk<StallRepository>()
    private val shopRepository = mockk<ShopRepository>()
    private val guildProvider = mockk<GuildProvider>()
    private val lang = mockk<LangService>(relaxed = true)
    private val signRenderer = ShopSignRenderer()
    @InjectMockKs private lateinit var listener: SignPlaceListener

    @BeforeTest fun setup() {
        MockBukkit.mock()
        mockkObject(ItemStackSerializer)
        every { ItemStackSerializer.serialize(any()) } returns "aXRlbQ=="
        every { lang.msg(any(), *anyVararg()) } returns Component.empty()
        MockKAnnotations.init(this)
    }

    @AfterTest fun teardown() {
        unmockkObject(ItemStackSerializer)
        MockBukkit.unmock()
    }

    @Test fun `new signs honor the current search default without changing an existing shop`() {
        val server = requireNotNull(MockBukkit.getMock())
        val world = server.addSimpleWorld("market")
        val player = server.addPlayer().apply {
            isOp = true
            inventory.setItemInMainHand(ItemStack(Material.DIAMOND))
        }
        val stall = mockk<Stall> { every { id } returns StallId("stall4") }
        val entry = spyk(listener)
        every { entry.findStallAt(any()) } returns stall
        every { entry.canManageStall(any(), any()) } returns true
        every { shopRepository.findBySign(any(), any(), any(), any()) } returns null
        val persisted = mutableListOf<Shop>()
        every { shopRepository.upsert(any()) } answers { firstArg<Shop>().also(persisted::add) }

        fun place(x: Int) {
            val event = mockk<SignChangeEvent>(relaxed = true)
            every { event.player } returns player
            every { event.lines() } returns mutableListOf(Component.text("[SELL]"), Component.text("1"), Component.text("10"))
            every { event.block } returns wallSignAt(world, x)
            entry.onSignPlace(event)
        }

        place(2)
        config.shop.searchDefault = false
        place(6)
        assertEquals(listOf(2 to true, 6 to false), persisted.map { it.signX to it.searchEnabled })
    }

    private fun wallSignAt(world: World, x: Int): Block {
        val sign = mockk<Block>()
        val chest = mockk<Block>(relaxed = true)
        val wall = mockk<WallSign>()
        every { sign.location } returns Location(world, x.toDouble(), 64.0, 0.0)
        every { sign.blockData } returns wall
        every { wall.facing } returns BlockFace.NORTH
        every { sign.getRelative(BlockFace.SOUTH) } returns chest
        every { chest.state } returns mockk<Container>()
        every { chest.location } returns Location(world, x.toDouble(), 64.0, 1.0)
        every { chest.world } returns world
        return sign
    }
}