package net.badgersmc.em.interaction.gui

import net.badgersmc.em.domain.stall.StallAccessSettings
import net.badgersmc.em.domain.stall.StallCapability
import net.badgersmc.em.interaction.StallAccessLabels
import net.badgersmc.em.interaction.gui.StallAccessLayout.Toggle
import org.bukkit.configuration.file.YamlConfiguration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** REQ-424: the stall access menu keeps a fixed, readable layout. */
class StallAccessLayoutTest {
    private val footer = setOf(
        StallAccessLayout.PREVIOUS_X, StallAccessLayout.FLAGS_X, StallAccessLayout.EFFECTS_X, StallAccessLayout.MIDDLE_X,
        StallAccessLayout.BLACKLIST_X, StallAccessLayout.ALLIES_X, StallAccessLayout.NEXT_X,
    )

    private fun occupied(placed: List<StallAccessLayout.Placed>): List<Pair<Int, Int>> =
        placed.flatMap { listOf(it.x to it.y, it.x to it.y + 1) } + (StallAccessLayout.GUIDE_X to StallAccessLayout.GUIDE_Y)

    @Test fun `the visitor page shows every visitor setting once, plus incoming potions`() {
        val capabilities = StallAccessLayout.visitor.mapNotNull { (it.toggle as? Toggle.Capability)?.capability }
        assertEquals(StallAccessLayout.visitorCapabilities, capabilities.toSet())
        assertEquals(capabilities.size, capabilities.toSet().size)
        assertTrue(StallAccessLayout.visitor.count { it.toggle == Toggle.IncomingPotions } == 1)
        assertEquals(StallAccessLayout.Placed(Toggle.MobBuckets, 6, 3),
            StallAccessLayout.visitor.single { it.toggle == Toggle.MobBuckets })
        assertTrue(StallAccessSettings.PRIVILEGED.none { it in capabilities }, "owner-only settings stay off the visitor page")
    }

    @Test fun `an ally page shows every capability once`() {
        val capabilities = StallAccessLayout.ally.map { (it.toggle as Toggle.Capability).capability }
        assertEquals(StallCapability.entries.toSet(), capabilities.toSet())
        assertEquals(capabilities.size, capabilities.toSet().size)
    }

    @Test fun `toggles, their state panes and the guide never overlap and stay above the footer`() {
        for (placed in listOf(StallAccessLayout.visitor, StallAccessLayout.ally)) {
            val slots = occupied(placed)
            assertEquals(slots.size, slots.toSet().size, "overlap in $slots")
            assertTrue(slots.all { (x, y) -> x in 0..8 && y in 0 until StallAccessLayout.FOOTER_Y })
        }
    }

    @Test fun `footer slots are distinct and inside the row`() {
        assertEquals(7, footer.size)
        assertTrue(footer.all { it in 0..8 })
    }

    @Test fun `pages and grid slots stay inside the content rows`() {
        assertEquals(1, StallAccessLayout.pages(0, 45))
        assertEquals(1, StallAccessLayout.pages(45, 45))
        assertEquals(2, StallAccessLayout.pages(46, 45))
        assertEquals(0 to 0, StallAccessLayout.gridSlot(0, 0))
        assertEquals(8 to 4, StallAccessLayout.gridSlot(StallAccessLayout.GRID_PER_PAGE - 1, 0))
        assertEquals(8 to 4, StallAccessLayout.gridSlot(StallAccessLayout.BLACKLIST_PER_PAGE - 1, 1))
        assertTrue(StallAccessLayout.gridSlot(0, 1) != (StallAccessLayout.BLACKLIST_ADD_X to 0))
    }

    @Test fun `guide text wraps into short tooltip lines without losing words`() {
        val text = StallAccessLabels().text("guide.flags.lore")
        val lines = StallAccessMenu.wrap(text)
        assertTrue(lines.size > 1)
        assertTrue(lines.all { it.length <= 36 })
        assertEquals(text, lines.joinToString(" "))
    }

    @Test fun `every stall access label has an English entry`() {
        val yaml = YamlConfiguration()
        yaml.loadFromString(javaClass.getResource("/lang/en_US.yml")!!.readText())
        val missing = StallAccessLabels.defaults.keys.filter { !yaml.isString("stall_access.$it") }
        assertEquals(emptyList(), missing)
    }
}
