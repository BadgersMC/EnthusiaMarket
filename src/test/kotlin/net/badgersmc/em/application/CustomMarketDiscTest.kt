package net.badgersmc.em.application

import io.mockk.*
import io.papermc.paper.datacomponent.DataComponentTypes.ITEM_MODEL
import io.papermc.paper.datacomponent.DataComponentTypes.JUKEBOX_PLAYABLE
import net.badgersmc.em.domain.shop.SignDirection
import net.badgersmc.em.interaction.linesForItem
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.*

class CustomMarketDiscTest {
    @BeforeTest fun start() { MockBukkit.mock() }
    @AfterTest fun stop() { MockBukkit.unmock() }

    private val discs = mapOf("silent_snow_disc" to "Silent Snow", "watcher_disc" to "Forgotten Melody")
    private fun record(model: String) = mockk<ItemStack>().also { item ->
        every { item.type } returns Material.MUSIC_DISC_11
        every { item.itemMeta } returns null
        every { item.getData(JUKEBOX_PLAYABLE) } returns null
        every { item.getData(ITEM_MODEL) } returns Key.key("enthusia", model)
    }

    @Test fun searchByTitleAndCategory() {
        val search = ShopSearchService()
        for ((model, title) in discs) {
            val item = record(model)
            for (query in listOf(title, "disc:$title", "Discs"))
                assertEquals(title, search.findMatch(true, item, query)?.track)
            assertNull(search.findMatch(true, item, "disc:11"))
        }
        assertNull(search.findMatch(true, record("unknown"), "Silent Snow"))
    }

    @Test fun signTitles() {
        for ((model, title) in discs) {
            val item = record(model)
            every { item.getData(JUKEBOX_PLAYABLE)!!.jukeboxSong().key } returns
                NamespacedKey("enthusia", title.lowercase().replace(' ', '_'))
            for (direction in listOf(SignDirection.BUY, SignDirection.SELL)) {
                val lines = ShopSignRenderer().linesForItem(direction, item, 1, "200")
                assertTrue(PlainTextComponentSerializer.plainText().serialize(lines[1]).contains(title))
            }
        }
    }

    @Test fun inheritedSongFallsBackButExplicitSongsTakePriority() {
        val item = record("watcher_disc")
        every { item.getData(JUKEBOX_PLAYABLE)!!.jukeboxSong().key } returns NamespacedKey.minecraft("11")
        assertEquals("Forgotten Melody", MusicDiscTitle.customTitle(item))
        every { item.getData(JUKEBOX_PLAYABLE)!!.jukeboxSong().key } returns NamespacedKey("other", "11")
        assertNull(MusicDiscTitle.customTitle(item))
        every { item.getData(JUKEBOX_PLAYABLE)!!.jukeboxSong().key } returns NamespacedKey("enthusia", "silent_snow")
        assertEquals("Silent Snow", MusicDiscTitle.customTitle(item))
    }

    @Test fun suggestions() {
        val names = MarketSearchSuggestions(listOf("MUSIC_DISC_11"), emptyList())
        for (title in discs.values) assertContains(names.matching(title.take(4)), title)
    }
}
