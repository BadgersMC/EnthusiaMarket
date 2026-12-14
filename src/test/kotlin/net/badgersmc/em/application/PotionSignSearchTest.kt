package net.badgersmc.em.application

import io.mockk.every
import io.mockk.mockk
import net.badgersmc.em.domain.shop.SignDirection
import net.badgersmc.em.interaction.linesForItem
import net.kyori.adventure.text.Component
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
import kotlin.test.assertTrue

class PotionSignSearchTest {
    private val search = ShopSearchService()

    @BeforeEach fun start() { MockBukkit.mock() }
    @AfterEach fun stop() { MockBukkit.unmock() }

    @Test fun `signs show the potion name and level`() {
        assertEquals("1x Strength II", signName(potion(Material.SPLASH_POTION, PotionType.STRONG_STRENGTH)))
        val extended = potion(Material.POTION, PotionType.LONG_STRENGTH)
        assertEquals("1x Strength", signName(extended))
        assertEquals("[SELL] Long", signName(extended, line = 0))
        assertEquals("1x Speed", signName(potion(Material.SPLASH_POTION, PotionType.LONG_SWIFTNESS)))
        assertEquals("Fire Resistance", signName(potion(Material.SPLASH_POTION, PotionType.LONG_FIRE_RESISTANCE)))
        assertEquals("[SELL] Long 1x", signName(potion(Material.SPLASH_POTION, PotionType.LONG_FIRE_RESISTANCE), line = 0))
        assertEquals("1x Invisibility", signName(potion(Material.SPLASH_POTION, PotionType.LONG_INVISIBILITY)))
        assertEquals("1x Runner", signName(potion(Material.SPLASH_POTION, PotionType.LONG_SWIFTNESS, Component.text("Runner"))))
    }

    @Test fun `very large quantities stay on the item line if the header would overflow`() {
        val extended = potion(Material.SPLASH_POTION, PotionType.LONG_FIRE_RESISTANCE)
        assertEquals("[SELL] Long", signName(extended, line = 0, amount = Int.MAX_VALUE))
        assertTrue(signName(extended, amount = Int.MAX_VALUE).startsWith("${Int.MAX_VALUE}x "))
    }

    @Test fun `search respects level form duration and hidden shops`() {
        val splash = potion(Material.SPLASH_POTION, PotionType.STRONG_STRENGTH)
        val drinkable = potion(Material.POTION, PotionType.STRENGTH)
        val extended = potion(Material.POTION, PotionType.LONG_STRENGTH)
        assertNotNull(search.findMatch(true, splash, "Strength II"))
        assertNotNull(search.findMatch(true, splash, "strength"))
        assertNotNull(search.findMatch(true, splash, "Splash Potion of Strength II"))
        assertNotNull(search.findMatch(true, extended, "Potion of Strength (Long)"))
        assertNotNull(search.findMatch(true, potion(Material.POTION, PotionType.WATER), "water"))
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

    private fun signName(item: ItemStack, line: Int = 1, amount: Int = 1): String = PlainTextComponentSerializer.plainText()
        .serialize(ShopSignRenderer().linesForItem(SignDirection.SELL, item, amount, "15")[line])

    private fun potion(material: Material, type: PotionType, name: Component? = null): ItemStack {
        val meta = mockk<PotionMeta> {
            every { basePotionType } returns type
            every { customEffects } returns emptyList()
            every { displayName() } returns name
        }
        return mockk {
            every { this@mockk.type } returns material
            every { itemMeta } returns meta
        }
    }
}
