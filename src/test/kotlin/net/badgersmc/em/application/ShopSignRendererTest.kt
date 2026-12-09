package net.badgersmc.em.application

import net.badgersmc.em.domain.shop.SignDirection
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import kotlin.test.Test
import kotlin.test.assertEquals

class ShopSignRendererTest {

    private val plain = PlainTextComponentSerializer.plainText()
    private val r = ShopSignRenderer()

    @Test fun `enchanted book names and levels fit common signs`() {
        for ((name, suffix) in listOf("Unbreaking" to " III", "Protection" to " IV", "Silk Touch" to "")) {
            val lines = r.lines(SignDirection.SELL, "enchanted_book", 1, "15",
                enchantedBook = ShopSignRenderer.EnchantedBookLabel(name, suffix))
            assertEquals("1x $name$suffix", plain.serialize(lines[1]))
        }
    }

    @Test fun `long enchanted book names keep their level and additional count`() {
        val lines = r.lines(SignDirection.SELL, "enchanted_book", 1, "15",
            enchantedBook = ShopSignRenderer.EnchantedBookLabel("Bane of Arthropods", " V +2"))
        assertEquals("1x Bane of… V +2", plain.serialize(lines[1]))
    }

    @Test fun `sell sign renders the four lines`() {
        val lines = r.lines(SignDirection.SELL, "diamond", 5, "100")
        assertEquals("[SELL]", plain.serialize(lines[0]))
        assertEquals("5x diamond", plain.serialize(lines[1]))
        assertEquals("100", plain.serialize(lines[2]))
        assertEquals("[Shop]", plain.serialize(lines[3]))
    }

    @Test fun `buy sign uses the BUY header`() {
        assertEquals("[BUY]", plain.serialize(r.lines(SignDirection.BUY, "iron_ingot", 1, "5")[0]))
    }

    @Test fun `trade sign renders cost display`() {
        val lines = r.lines(SignDirection.TRADE, "diamond", 2, "16x emerald")
        assertEquals("[TRADE]", plain.serialize(lines[0]))
        assertEquals("2x diamond", plain.serialize(lines[1]))
        assertEquals("16x emerald", plain.serialize(lines[2]))
        assertEquals("[Shop]", plain.serialize(lines[3]))
    }

    @Test fun `custom display name shown on sign line 1`() {
        val customName = Component.text("Legendary Sword", NamedTextColor.GOLD)
        val lines = r.lines(SignDirection.SELL, "diamond_sword", 1, "500", displayName = customName)
        assertEquals("1x Legendary S…", plain.serialize(lines[1]))
        val childColor = lines[1].children().firstOrNull()?.color()
        assertEquals(NamedTextColor.GOLD, childColor)
    }

    @Test fun `long custom name truncated with ellipsis preserving color`() {
        val customName = Component.text("Super Long Epic Diamond Sword of Doom", NamedTextColor.RED)
        val lines = r.lines(SignDirection.SELL, "diamond_sword", 1, "500", displayName = customName)
        assertEquals("1x Super Long…", plain.serialize(lines[1]))
        val childColor = lines[1].children().firstOrNull()?.color()
        assertEquals(NamedTextColor.RED, childColor)
    }

    @Test fun `no custom name falls back to material name`() {
        val lines = r.lines(SignDirection.SELL, "diamond", 5, "100")
        assertEquals("5x diamond", plain.serialize(lines[1]))
    }

    @Test fun `long material name truncated`() {
        val lines = r.lines(SignDirection.SELL, "netherite_ingot", 1, "1000")
        assertEquals("1x netherite i…", plain.serialize(lines[1]))
    }

    @Test fun `MiniMessage gradient display name preserved on sign`() {
        val gradientName = net.kyori.adventure.text.minimessage.MiniMessage.miniMessage()
            .deserialize("<gradient:red:gold>Epic Sword</gradient>")
        val lines = r.lines(SignDirection.SELL, "diamond_sword", 1, "500", displayName = gradientName)
        assertEquals("1x Epic Sword", plain.serialize(lines[1]))
        // Gradient display name must not be flattened to plain text — verify
        // the appended component has children (gradient produces per-char styling)
        val itemChild = lines[1].children()
        assert(itemChild.isNotEmpty()) { "gradient display name was flattened — no children found" }
    }

    @Test fun `unparsed MiniMessage display name parsed on sign`() {
        // Simulate a plugin storing MiniMessage as literal text (common with Nexo/ItemsAdder)
        val raw = Component.text("<b><color:#FF0000>† GOD †</color></b>")
        val lines = r.lines(SignDirection.SELL, "diamond_helmet", 1, "120", displayName = raw)
        // Must NOT show raw markup — must show parsed text without tags
        val line2 = plain.serialize(lines[1])
        assertEquals("1x † GOD †", line2)
        // Must have children (MiniMessage was parsed into a styled component tree)
        assert(lines[1].children().isNotEmpty()) { "MiniMessage not parsed — no children" }
        // Any descendant should have bold, red, or non-default styling
        val allDescendants = collectDescendants(lines[1])
        val anyStyled = allDescendants.any {
            it.color() != null ||
                it.style().hasDecoration(net.kyori.adventure.text.format.TextDecoration.BOLD) ||
                it.style().hasDecoration(net.kyori.adventure.text.format.TextDecoration.ITALIC)
        }
        assert(anyStyled) { "MiniMessage styling not applied — all descendants have default style" }
    }

    /** Recurse into children to collect all nested components. */
    private fun collectDescendants(component: net.kyori.adventure.text.Component): List<net.kyori.adventure.text.Component> {
        return component.children() + component.children().flatMap { collectDescendants(it) }
    }

    @Test fun `plain display name without MiniMessage not re-parsed`() {
        val plainName = Component.text("† GOD †")
        val lines = r.lines(SignDirection.SELL, "diamond_helmet", 1, "120", displayName = plainName)
        assertEquals("1x † GOD †", plain.serialize(lines[1]))
        // Should remain as-is — not get re-parsed (no MiniMessage tags detected)
    }

    @Test fun `blank custom names fall back to the listed material in every shop direction`() {
        for (direction in SignDirection.entries) {
            for (customName in listOf(Component.empty(), Component.text(" \n\u200B "))) {
                val lines = r.lines(direction, "pale_moss_block", 64, "10", customName)
                assertEquals("64x pale moss b…", plain.serialize(lines[1]))
                assertEquals("10", plain.serialize(lines[2]))
            }
        }
    }

    @Test fun `similar materials retain the start of the distinguishing word`() {
        val lines = r.lines(SignDirection.SELL, "pale_moss_carpet", 64, "10")
        assertEquals("64x pale moss c…", plain.serialize(lines[1]))
    }

    @Test fun `wide bold names leave room for the full quantity prefix`() {
        val customName = Component.text("WWWWWWWWWWW").decorate(
            net.kyori.adventure.text.format.TextDecoration.BOLD,
        )
        val lines = r.lines(SignDirection.SELL, "pale_moss_block", 64, "10", customName)
        assertEquals("64x WWWWWWWW…", plain.serialize(lines[1]))
    }
}
