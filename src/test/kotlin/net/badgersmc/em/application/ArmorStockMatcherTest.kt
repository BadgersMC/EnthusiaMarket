package net.badgersmc.em.application

import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.verify
import io.papermc.paper.datacomponent.DataComponentType
import io.papermc.paper.datacomponent.DataComponentTypes.REPAIR_COST
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.mockbukkit.mockbukkit.MockBukkit
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ArmorStockMatcherTest {
    @BeforeEach fun start() { MockBukkit.mock() }
    @AfterEach fun stop() { MockBukkit.unmock() }

    @Test fun `armor matcher asks Paper to ignore only prior anvil work`() {
        val template = item(Material.DIAMOND_CHESTPLATE)
        val pristine = item(Material.DIAMOND_CHESTPLATE)
        val damaged = item(Material.DIAMOND_CHESTPLATE)
        every { pristine.matchesWithoutData(template, setOf(REPAIR_COST), true) } returns true
        every { damaged.matchesWithoutData(template, setOf(REPAIR_COST), true) } returns false

        val matches = ItemStackMatch.stockMatcher(template)
        assertTrue(matches(pristine))
        assertFalse(matches(damaged))
        verify(exactly = 1) { damaged.matchesWithoutData(template, setOf(REPAIR_COST), true) }
    }

    @Test fun `only empty custom data is removed before retrying an armor stock match`() {
        val customData = mockk<DataComponentType> {
            every { key } returns NamespacedKey.minecraft("custom_data")
        }
        val template = item(Material.DIAMOND_HELMET)
        val empty = item(Material.DIAMOND_HELMET)
        val tagged = item(Material.DIAMOND_HELMET)
        val normalized = item(Material.DIAMOND_HELMET)
        every { empty.dataTypes } returns setOf(customData)
        every { tagged.dataTypes } returns setOf(customData)
        every { empty.serializeAsBytes() } returns customDataBytes(tagged = false)
        every { tagged.serializeAsBytes() } returns customDataBytes(tagged = true)
        every { empty.clone() } returns normalized
        justRun { normalized.resetData(customData) }
        every { empty.matchesWithoutData(template, setOf(REPAIR_COST), true) } returns false
        every { tagged.matchesWithoutData(template, setOf(REPAIR_COST), true) } returns false
        every { normalized.matchesWithoutData(template, setOf(REPAIR_COST), true) } returns true

        val matches = ItemStackMatch.stockMatcher(template)
        assertTrue(matches(empty))
        assertFalse(matches(tagged))
        verify(exactly = 0) { empty.resetData(any()) }
        verify(exactly = 0) { tagged.clone() }
    }

    private fun customDataBytes(tagged: Boolean): ByteArray {
        val buffer = ByteArrayOutputStream()
        DataOutputStream(buffer).use { output ->
            output.writeByte(10)
            output.writeUTF("")
            output.writeByte(10)
            output.writeUTF("components")
            output.writeByte(10)
            output.writeUTF("minecraft:custom_data")
            if (tagged) {
                output.writeByte(8)
                output.writeUTF("marker")
                output.writeUTF("meaningful")
            }
            repeat(3) { output.writeByte(0) }
        }
        return buffer.toByteArray()
    }

    @Test fun `ordinary gear keeps its original matcher`() {
        val template = item(Material.DIAMOND_SWORD)
        val candidate = item(Material.DIAMOND_SWORD)
        assertFalse(ItemStackMatch.stockMatcher(template)(candidate))
        verify(exactly = 0) { candidate.matchesWithoutData(any(), any(), any()) }
    }

    private fun item(material: Material): ItemStack = mockk {
        every { type } returns material
        every { isSimilar(any()) } returns false
        every { itemMeta } returns null
        every { dataTypes } returns emptySet()
    }
}
