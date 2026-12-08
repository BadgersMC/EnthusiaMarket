package net.badgersmc.em.application

import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.Material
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
        buyer.setItem(1, bought)
        val shop = Bukkit.createInventory(null, 9)

        assertTrue(InventoryTradeDelivery.restoreDelivered(buyer, shop, listOf(bought)))
        assertEquals(preexisting, buyer.getItem(0))
        assertNull(buyer.getItem(1))
        assertEquals(bought, shop.getItem(0))
    }

    @Test fun `rollback never restores quantities it could not reclaim`() {
        val buyer = Bukkit.createInventory(null, 9)
        val shop = Bukkit.createInventory(null, 9)
        buyer.setItem(0, ItemStack(Material.DIAMOND, 2))

        assertFalse(InventoryTradeDelivery.restoreDelivered(buyer, shop, listOf(ItemStack(Material.DIAMOND, 3))))
        assertEquals(2, shop.getItem(0)?.amount)
        assertNull(buyer.getItem(0))
    }
}
