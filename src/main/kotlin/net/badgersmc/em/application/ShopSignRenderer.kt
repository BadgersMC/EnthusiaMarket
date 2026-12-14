package net.badgersmc.em.application

import net.badgersmc.em.interaction.MarketText
import net.badgersmc.em.domain.shop.SignDirection
import net.badgersmc.nexus.annotations.Service
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer

/**
 * Pure renderer for the four shop-sign lines (ItemShops parity). Extracted from
 * SignPlaceListener so shop creation and `/shop admin fix` produce identical signs.
 * Bukkit-free: the caller passes the already-resolved sell-item material name.
 */
@Service
class ShopSignRenderer {

    private val minimessage = MiniMessage.miniMessage()

    data class CompactItemLabel(
        val name: String,
        val suffix: String,
        val headerDetail: String = "",
        val moveQuantityToFit: Boolean = false,
    )

    /** [SELL]/[BUY]/[TRADE] header · `Nx material` · cost display · [Shop]. */
    fun lines(
        direction: SignDirection,
        sellMaterialName: String,
        sellAmount: Int,
        costDisplay: String,
        displayName: Component? = null,
        compactLabel: CompactItemLabel? = null,
        headerOverride: Component? = null,
    ): List<Component> {
        val headerTag = when (direction) {
            SignDirection.BUY -> "#FFCF1F"
            SignDirection.TRADE -> "#E4AB65"
            else -> "#F2B66D"
        }
        val shadow = "<shadow:#000000:1>"
        val quantity = "${sellAmount}x "
        val quantityWidth = quantity.sumOf { glyphWidth(it.code, bold = false) }
        val detail = compactLabel?.headerDetail?.takeIf { it.isNotEmpty() }?.let { " $it" }.orEmpty()
        val headerText = headerOverride?.let { PlainTextComponentSerializer.plainText().serialize(it) }
            ?: "[${direction.name}]"
        val headerWidth = (headerText + detail).sumOf { glyphWidth(it.code, bold = false) }
        val moveQuantity = compactLabel?.moveQuantityToFit == true &&
            headerWidth + quantityWidth <= WALL_SIGN_WIDTH &&
            (compactLabel.name + compactLabel.suffix).sumOf { enchantmentGlyphWidth(it.code, false) } >
            WALL_SIGN_WIDTH - quantityWidth
        val availableWidth = WALL_SIGN_WIDTH - if (moveQuantity) 0 else quantityWidth
        val customName = displayName?.let(::parseMiniMessageIfNeeded)
        val itemName = compactLabel?.let { label ->
            val nameWidth = availableWidth - label.suffix.sumOf { enchantmentGlyphWidth(it.code, false) }
            fitItemName(Component.text(label.name, MarketText.cream), nameWidth, ::enchantmentGlyphWidth)
                ?.append(Component.text(label.suffix, MarketText.cream))
        } ?: customName?.let { fitItemName(it, availableWidth) }
            ?: fitItemName(Component.text(sellMaterialName.replace('_', ' '), MarketText.cream), availableWidth)
            ?: Component.text("item", MarketText.cream)
        // Escape user-provided strings to prevent MiniMessage injection
        val safeCost = minimessage.escapeTags(costDisplay)
        val safeDir = minimessage.escapeTags(direction.name)
        val header = if (moveQuantity) "$detail ${quantity.trimEnd()}" else detail
        return listOf(
            (headerOverride ?: minimessage.deserialize("$shadow<$headerTag>[$safeDir]</$headerTag></shadow>"))
                .append(Component.text(header, MarketText.cream)),
            if (moveQuantity) itemName else minimessage.deserialize("$shadow<#FFF6E0>${quantity}</#FFF6E0></shadow>")
                .append(itemName),
            minimessage.deserialize("$shadow<#FFCF1F>$safeCost</#FFCF1F></shadow>"),
            minimessage.deserialize("$shadow<#FFCF1F>[Shop]</#FFCF1F></shadow>"),
        )
    }

    /**
     * Use a conservative default-font width so the client does not wrap the item
     * off the sign after the quantity. Resource packs can override font metrics.
     */
    private fun fitItemName(
        display: Component,
        availableWidth: Int,
        widthOf: (Int, Boolean) -> Int = ::glyphWidth,
    ): Component? {
        val plain = PlainTextComponentSerializer.plainText().serialize(display)
        val singleLine = plain
            .replace(UNPRINTABLE, "")
            .replace(WHITESPACE, " ")
            .trim()
        if (singleLine.isEmpty()) return null

        val codePoints = singleLine.codePoints().toArray()
        val bold = hasBoldText(display)
        if (codePoints.sumOf { widthOf(it, bold) } <= availableWidth) {
            return if (singleLine == plain) display else Component.text(singleLine, display.style())
        }

        var remainingWidth = availableWidth - widthOf(ELLIPSIS.code, bold)
        val shortened = StringBuilder()
        for (codePoint in codePoints) {
            remainingWidth -= widthOf(codePoint, bold)
            if (remainingWidth < 0) break
            shortened.appendCodePoint(codePoint)
        }
        if (shortened.isEmpty()) return null
        return Component.text(shortened.toString().trimEnd() + ELLIPSIS, display.style())
    }

    private fun hasBoldText(component: Component): Boolean =
        component.decoration(TextDecoration.BOLD) == TextDecoration.State.TRUE ||
            component.children().any(::hasBoldText)

    private fun glyphWidth(codePoint: Int, bold: Boolean): Int {
        if (codePoint == ' '.code) return if (bold) 5 else 4
        val regularWidth = when (codePoint) {
            'l'.code -> 3
            in 0x21..0x7E -> 6
            ELLIPSIS.code -> 9
            else -> 12
        }
        return regularWidth + if (bold) 1 else 0
    }

    private fun enchantmentGlyphWidth(codePoint: Int, bold: Boolean): Int = when (codePoint) {
        'i'.code -> 2
        'I'.code, 't'.code -> 4
        'f'.code, 'k'.code -> 5
        else -> glyphWidth(codePoint, bold)
    }

    private companion object {
        const val WALL_SIGN_WIDTH = 90
        const val ELLIPSIS = '…'
        val UNPRINTABLE = Regex("[\\p{Cf}\\p{Co}\\p{Cc}&&[^\\s]]")
        val WHITESPACE = Regex("[\\s\\p{Z}]+")
    }

    /**
     * Detect unparsed MiniMessage strings embedded in a plain-text display name
     * and parse them. Plugins like Nexo/ItemsAdder often set display names as
     * literal MiniMessage strings rather than pre-parsed Components. If the
     * [display] has no styled children and its plain text looks like MiniMessage
     * (contains '<' tags), attempt to deserialize it. Falls back gracefully on
     * parse failure.
     */
    private fun parseMiniMessageIfNeeded(display: Component): Component {
        val plain = PlainTextComponentSerializer.plainText().serialize(display)
        // Must look like MiniMessage AND not already be a styled component
        val looksLikeMini = plain.contains('<') &&
            (plain.contains("</") || plain.contains("color:") || plain.contains("gradient:"))
        if (!looksLikeMini) return display

        // If the component already has styled children (per-char colors, etc.),
        // it's already parsed — don't touch it
        if (display.children().any { hasStyledChildren(it) }) return display

        return try {
            MiniMessage.miniMessage().deserialize(plain)
        } catch (_: Exception) {
            display // Parse failed — return original
        }
    }

    private fun hasStyledChildren(component: Component): Boolean {
        val s = component.style()
        return s.color() != null ||
            s.hasDecoration(TextDecoration.BOLD) ||
            s.hasDecoration(TextDecoration.ITALIC) ||
            component.children().isNotEmpty()
    }
}
