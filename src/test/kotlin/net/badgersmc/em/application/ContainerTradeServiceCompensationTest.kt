package net.badgersmc.em.application

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import net.badgersmc.em.domain.ports.EconomyProvider
import net.badgersmc.em.domain.shop.Shop
import net.badgersmc.em.domain.shop.SignDirection
import net.badgersmc.em.domain.stall.OwnerRef
import net.badgersmc.em.domain.stall.RentTerms
import net.badgersmc.em.domain.stall.Stall
import net.badgersmc.em.domain.stall.StallId
import net.badgersmc.em.domain.stall.StallRepository
import net.badgersmc.em.domain.stall.StallState
import net.badgersmc.em.events.PostShopTransactionEvent
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.block.Container
import org.bukkit.entity.Player
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.PlayerInventory
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.ServerMock
import java.time.Instant
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertIs

class ContainerTradeServiceCompensationTest {
    private lateinit var server: ServerMock
    private val playerId = UUID.randomUUID()
    private val ownerId = UUID.randomUUID()

    @BeforeEach fun start() { server = MockBukkit.mock() }
    @AfterEach fun stop() { MockBukkit.unmock() }

    // Model Bukkit's documented mutation on both Inventory operations while storing real mock-server items.
    private fun fixtureInventory(view: Inventory, storage: Inventory, diamondAcceptLimit: Int) {
        every { view.storageContents } answers { storage.storageContents }
        every { view.addItem(any()) } answers {
            val arg = firstArg<Array<out ItemStack>>().single()
            val requested = arg.amount
            val attempt = if (arg.type == Material.DIAMOND) minOf(requested, diamondAcceptLimit) else requested
            val rejected = storage.addItem(arg.clone().apply { amount = attempt }).values.sumOf { it.amount }
            val remaining = requested - attempt + rejected
            arg.amount = remaining
            if (remaining == 0) hashMapOf() else hashMapOf(0 to arg)
        }
        every { view.removeItem(any()) } answers {
            val arg = firstArg<Array<out ItemStack>>().single()
            val remaining = storage.removeItem(arg.clone()).values.sumOf { it.amount }
            arg.amount = remaining
            if (remaining == 0) hashMapOf() else hashMapOf(0 to arg)
        }
    }

    private fun count(storage: Inventory, material: Material) =
        storage.storageContents.filterNotNull().filter { it.type == material }.sumOf { it.amount }

    private inner class Fixture(direction: SignDirection, playerLimit: Int = 6, containerLimit: Int = 10) {
        val playerStorage = Bukkit.createInventory(null, 9)
        val stockStorage = Bukkit.createInventory(null, 9)
        val playerView = mockk<PlayerInventory>()
        val stockView = mockk<Inventory>()
        val player = mockk<Player>(relaxed = true)
        val container = mockk<Container>()
        val vault = mockk<ShopVaultService>(relaxed = true)
        val economy = mockk<EconomyProvider>()
        val repo = mockk<StallRepository>()
        val shop = Shop(
            stallId = "stall_fixture", owner = ownerId, direction = direction,
            signWorld = "fixture", signX = 10, signY = 64, signZ = 10,
            containerWorld = "fixture", containerX = 11, containerY = 64, containerZ = 10,
            sellItem = "diamond", sellAmount = 10, costItem = "coal", costAmount = 5,
        )
        val trade = object : ContainerTradeService(repo, economy, null, shopVault = vault, shopRepository = mockk()) {
            override fun deserializeStack(base64: String): ItemStack =
                ItemStack(if (base64 == "diamond") Material.DIAMOND else Material.COAL)
            override fun getPlayer(uuid: UUID) = player
            override fun getContainer(shop: Shop) = container
        }

        init {
            fixtureInventory(playerView, playerStorage, playerLimit)
            fixtureInventory(stockView, stockStorage, containerLimit)
            every { player.inventory } returns playerView
            every { player.uniqueId } returns playerId
            every { container.inventory } returns stockView
            every { economy.balance(any()) } returns 100L
            every { economy.withdraw(any(), any()) } returns true
            every { economy.deposit(any(), any()) } returns true
            every { repo.findById(StallId(shop.stallId)) } returns Stall(
                id = StallId(shop.stallId), regionId = shop.stallId, world = "fixture",
                state = StallState.OWNED, owner = OwnerRef.solo(ownerId),
                ownerSince = Instant.EPOCH, winningBid = 100L, rentTerms = RentTerms.formula(0.01),
            )
        }

        fun assertNoSale() {
            server.pluginManager.assertEventNotFired(PostShopTransactionEvent::class.java)
        }
    }

    @Test fun `sell restores item counts and reverses payments once after partial delivery`() {
        val f = Fixture(SignDirection.SELL, containerLimit = Int.MAX_VALUE)
        f.stockStorage.addItem(ItemStack(Material.DIAMOND, 10))
        f.playerStorage.addItem(ItemStack(Material.DIAMOND, 2))
        assertIs<ContainerTradeResult.CompensationFailed>(f.trade.executeSell(f.shop, playerId))
        assertEquals(10, count(f.stockStorage, Material.DIAMOND))
        assertEquals(2, count(f.playerStorage, Material.DIAMOND))
        verify(exactly = 1) { f.economy.withdraw(playerId, 5L) }
        verify(exactly = 1) { f.economy.deposit(ownerId, 5L) }
        verify(exactly = 1) { f.economy.withdraw(ownerId, 5L) }
        verify(exactly = 1) { f.economy.deposit(playerId, 5L) }
        f.assertNoSale()
    }

    @Test fun `buy restores source and destination after partial container acceptance without payment`() {
        val f = Fixture(SignDirection.BUY, playerLimit = Int.MAX_VALUE, containerLimit = 6)
        f.playerStorage.addItem(ItemStack(Material.DIAMOND, 10))
        f.stockStorage.addItem(ItemStack(Material.DIAMOND, 2))
        assertIs<ContainerTradeResult.Failure>(f.trade.executeBuy(f.shop, playerId))
        assertEquals(10, count(f.playerStorage, Material.DIAMOND))
        assertEquals(2, count(f.stockStorage, Material.DIAMOND))
        verify(exactly = 0) { f.economy.withdraw(any(), any()) }
        verify(exactly = 0) { f.economy.deposit(any(), any()) }
        f.assertNoSale()
    }

    @Test fun `buy payment rejection restores the recorded full delivery without touching pre-existing stock`() {
        val f = Fixture(SignDirection.BUY, playerLimit = Int.MAX_VALUE, containerLimit = Int.MAX_VALUE)
        f.playerStorage.addItem(ItemStack(Material.DIAMOND, 10))
        f.stockStorage.addItem(ItemStack(Material.DIAMOND, 2))
        every { f.economy.withdraw(ownerId, 5L) } returns false
        assertIs<ContainerTradeResult.CompensationFailed>(f.trade.executeBuy(f.shop, playerId))
        assertEquals(10, count(f.playerStorage, Material.DIAMOND))
        assertEquals(2, count(f.stockStorage, Material.DIAMOND))
        verify(exactly = 0) { f.economy.deposit(any(), any()) }
        f.assertNoSale()
    }

    @Test fun `failed direct barter restores the actual payment and stock without vault writes`() {
        val f = Fixture(SignDirection.TRADE)
        f.playerStorage.addItem(ItemStack(Material.COAL, 5))
        f.stockStorage.addItem(ItemStack(Material.DIAMOND, 10))
        assertIs<ContainerTradeResult.CompensationFailed>(f.trade.executeTrade(f.shop, playerId))
        assertEquals(5, count(f.playerStorage, Material.COAL))
        assertEquals(0, count(f.playerStorage, Material.DIAMOND))
        assertEquals(10, count(f.stockStorage, Material.DIAMOND))
        verify(exactly = 0) { f.vault.deposit(any(), any(), any()) }
        f.assertNoSale()
    }

    @Test fun `failed placement barter leaves the staged payment alone and returns stock`() {
        val f = Fixture(SignDirection.TRADE)
        val placed = ItemStack(Material.COAL, 5)
        f.stockStorage.addItem(ItemStack(Material.DIAMOND, 10))
        assertIs<ContainerTradeResult.CompensationFailed>(f.trade.executeTradeWithItem(f.shop, playerId, placed, 1))
        assertEquals(5, placed.amount)
        assertEquals(0, count(f.playerStorage, Material.DIAMOND))
        assertEquals(10, count(f.stockStorage, Material.DIAMOND))
        verify(exactly = 0) { f.vault.deposit(any(), any(), any()) }
        f.assertNoSale()
    }
}
