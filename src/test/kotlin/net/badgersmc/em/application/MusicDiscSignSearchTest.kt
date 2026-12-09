package net.badgersmc.em.application

import net.badgersmc.em.domain.shop.SignDirection
import net.badgersmc.em.interaction.linesForItem
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class MusicDiscSignSearchTest {
    private val search = ShopSearchService()

    @BeforeEach fun start() { MockBukkit.mock() }
    @AfterEach fun stop() { MockBukkit.unmock() }

    @Test fun `signs show the track title within the item line`() {
        assertEquals("1x Pigstep", name(Material.MUSIC_DISC_PIGSTEP))
        assertEquals("1x Creator (Box)", name(Material.MUSIC_DISC_CREATOR_MUSIC_BOX))
        assertEquals("1x 5", name(Material.MUSIC_DISC_5))
    }

    @Test fun `search supports plain titles exact disc titles and old material names`() {
        assertNotNull(search.findMatch(true, ItemStack(Material.MUSIC_DISC_PIGSTEP), "Pigstep"))
        assertNotNull(search.findMatch(true, ItemStack(Material.MUSIC_DISC_5), "5"))
        assertNotNull(search.findMatch(true, ItemStack(Material.MUSIC_DISC_5), "disc:5"))
        assertNotNull(search.findMatch(true, ItemStack(Material.MUSIC_DISC_CREATOR_MUSIC_BOX), "disc:Creator (Music Box)"))
        assertNotNull(search.findMatch(true, ItemStack(Material.MUSIC_DISC_CAT), "item:music_disc_cat"))
        assertNull(search.findMatch(true, ItemStack(Material.MUSIC_DISC_CREATOR_MUSIC_BOX), "disc:Creator"))
        assertNull(search.findMatch(true, ItemStack(Material.CAT_SPAWN_EGG), "disc:cat"))
        assertNull(search.findMatch(false, ItemStack(Material.MUSIC_DISC_CAT), "cat"))
    }

    private fun name(material: Material): String = PlainTextComponentSerializer.plainText()
        .serialize(ShopSignRenderer().linesForItem(SignDirection.SELL, ItemStack(material), 1, "5")[1])
}
