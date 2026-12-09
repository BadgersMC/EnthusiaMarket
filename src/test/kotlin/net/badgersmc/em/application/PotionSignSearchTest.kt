package net.badgersmc.em.application

import io.mockk.every
import io.mockk.mockk
import net.badgersmc.em.domain.shop.SignDirection
import net.badgersmc.em.interaction.linesForItem
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.PotionMeta
import org.bukkit.potion.PotionType
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PotionSignSearchTest {
    private val search = ShopSearchService()

    @BeforeEach fun start() { MockBukkit.mock() }
    @AfterEach fun stop() { MockBukkit.unmock() }

    @Test fun `signs show the potion name and level`() {
        assertEquals("1x Strength II", signName(potion(Material.SPLASH_POTION, PotionType.STRONG_STRENGTH)))
        assertEquals("1x Strength Long", signName(potion(Material.POTION, PotionType.LONG_STRENGTH)))
    }

    @Test fun `search respects level form duration and hidden shops`() {
        val splash = potion(Material.SPLASH_POTION, PotionType.STRONG_STRENGTH)
        val drinkable = potion(Material.POTION, PotionType.STRENGTH)
        val extended = potion(Material.POTION, PotionType.LONG_STRENGTH)
        assertNotNull(search.findMatch(true, splash, "Strength II"))
        assertNotNull(search.findMatch(true, splash, "potion:splash strength 2"))
        assertNotNull(search.findMatch(true, splash, "item:splash potion"))
        assertNotNull(search.findMatch(true, drinkable, "Strength"))
        assertNotNull(search.findMatch(true, extended, "potion:extended strength"))
        assertNotNull(search.findMatch(true, extended, "Strength Long"))
        assertNull(search.findMatch(true, drinkable, "Strength II"))
        assertNull(search.findMatch(true, drinkable, "potion:splash strength"))
        assertNull(search.findMatch(true, drinkable, "potion:extended strength"))
        assertNull(search.findMatch(false, splash, "Strength II"))
        assertNull(search.tickerMaterial("potion:splash strength 2"))
    }

    private fun signName(item: ItemStack): String = PlainTextComponentSerializer.plainText()
        .serialize(ShopSignRenderer().linesForItem(SignDirection.SELL, item, 1, "15")[1])

    private fun potion(material: Material, type: PotionType): ItemStack {
        val meta = mockk<PotionMeta> {
            every { basePotionType } returns type
            every { customEffects } returns emptyList()
            every { displayName() } returns null
        }
        return mockk {
            every { this@mockk.type } returns material
            every { itemMeta } returns meta
        }
    }
}
