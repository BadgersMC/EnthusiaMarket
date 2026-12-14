package net.badgersmc.em.application

import io.mockk.every
import io.mockk.mockk
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InventoryTradeDeliveryTest {
    @BeforeEach fun start() { MockBukkit.mock() }
    @AfterEach fun stop() { MockBukkit.unmock() }

    @Test fun `rollback restores each actual variant and leaves preexisting stock alone`() {
        val bought = ItemStack(Material.SHULKER_BOX).apply { editMeta { it.displayName(Component.text("Actual stock")) } }
        val preexisting = ItemStack(Material.SHULKER_BOX)
        val buyer = Bukkit.createInventory(null, 9)
        buyer.setItem(0, preexisting)
        val shop = Bukkit.createInventory(null, 9)

        val delivery = InventoryTradeDelivery.deliver(buyer, listOf(bought))
        assertTrue(InventoryTradeDelivery.rollback(buyer, shop, delivery))
        assertEquals(preexisting, buyer.getItem(0))
        assertNull(buyer.getItem(1))
        assertEquals(bought, shop.getItem(0))
    }

    @Test fun `rollback never restores quantities it could not reclaim`() {
        val buyer = Bukkit.createInventory(null, 9)
        val shop = Bukkit.createInventory(null, 9)
        val delivery = InventoryTradeDelivery.deliver(buyer, listOf(ItemStack(Material.DIAMOND, 3)))
        buyer.setItem(0, ItemStack(Material.DIAMOND, 2))

        assertFalse(InventoryTradeDelivery.rollback(buyer, shop, delivery))
        assertEquals(2, shop.getItem(0)?.amount)
        assertNull(buyer.getItem(0))
    }

    @Test fun `mutation of add and remove arguments cannot change recorded delivery or returned quantity`() {
        val collected = ItemStack(Material.DIAMOND, 10)
        val recipient = mockk<Inventory>()
        var availableToReclaim = 5
        every { recipient.addItem(any()) } answers {
            val arg = firstArg<Array<out ItemStack>>().single()
            arg.amount = 4 // Accepted six; the API returns the same remainder argument.
            hashMapOf(0 to arg)
        }
        every { recipient.removeItem(any()) } answers {
            val arg = firstArg<Array<out ItemStack>>().single()
            val removed = minOf(arg.amount, availableToReclaim)
            availableToReclaim -= removed
            arg.amount -= removed
            if (arg.amount == 0) hashMapOf() else hashMapOf(0 to arg)
        }
        val origin = Bukkit.createInventory(null, 9)

        val delivery = InventoryTradeDelivery.deliver(recipient, listOf(collected))
        assertEquals(10, collected.amount)
        assertEquals(6, delivery.lines.single().delivered)
        assertEquals(4, delivery.leftoverAmount)
        assertFalse(InventoryTradeDelivery.rollback(recipient, origin, delivery))
        assertEquals(9, origin.getItem(0)?.amount, "Only undelivered stock and reclaimed items may be returned")
    }

    @Test fun `collection accounts for the requested amount before removeItem resizes its argument`() {
        val source = mockk<Inventory>()
        val actual = ItemStack(Material.DIAMOND, 10).apply { editMeta { it.displayName(Component.text("Actual stock")) } }
        every { source.storageContents } returns arrayOf(actual)
        every { source.removeItem(any()) } answers {
            val arg = firstArg<Array<out ItemStack>>().single()
            arg.amount = 4
            hashMapOf(0 to arg)
        }
        val (removed, missing) = removeAndCollectSimilar(source, ItemStack(Material.DIAMOND), 10) { true }
        assertEquals(actual.clone().apply { amount = 6 }, removed.single())
        assertEquals(4, missing.values.single().amount)
        assertEquals(10, actual.amount)
    }
}
