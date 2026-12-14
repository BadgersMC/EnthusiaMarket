package net.badgersmc.em.application

import io.mockk.*
import io.papermc.paper.datacomponent.DataComponentTypes.JUKEBOX_PLAYABLE
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.*

class SilentSnowSearchTest {
    @BeforeTest fun start() { MockBukkit.mock() }
    @AfterTest fun stop() { MockBukkit.unmock() }

    @Test fun `Silent Snow is distinct from vanilla 11 in market results`() {
        val custom = mockk<ItemStack>()
        every { custom.type } returns Material.MUSIC_DISC_11
        every { custom.itemMeta } returns null
        every { custom.getData(JUKEBOX_PLAYABLE)!!.jukeboxSong().key } returns NamespacedKey("enthusia", "silent_snow")
        val search = ShopSearchService()
        assertNotNull(search.findMatch(true, custom, "disc:Silent Snow"))
        assertEquals("Silent Snow", search.findMatch(true, custom, "Discs")?.track)
        assertNotNull(search.findMatch(true, custom, "Silent Snow"))
        assertNull(search.findMatch(true, custom, "disc:11"))
        val vanilla = ItemStack(Material.MUSIC_DISC_11)
        assertNull(search.findMatch(true, vanilla, "disc:Silent Snow"))
        assertNotNull(search.findMatch(true, vanilla, "disc:11"))
    }
}
