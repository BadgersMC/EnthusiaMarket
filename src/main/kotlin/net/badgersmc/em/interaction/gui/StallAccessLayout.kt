package net.badgersmc.em.interaction.gui

import net.badgersmc.em.domain.stall.StallAccessSettings
import net.badgersmc.em.domain.stall.StallCapability

/**
 * REQ-424: fixed slot layout for the stall access menu (6 rows). Rows 0-4 hold the section's content,
 * row 5 is a fixed footer of section tabs and page arrows. On the toggle pages each setting sits in a
 * group with its Allowed/Blocked indicator in the slot directly below it. Pure, so the layout is tested
 * without a server.
 */
internal object StallAccessLayout {
    const val ROWS = 6
    const val FOOTER_Y = 5

    /** A toggle on the visitor or ally page. */
    sealed interface Toggle {
        data class Capability(val capability: StallCapability) : Toggle
        /** Incoming splash/lingering potions (visitor page only). */
        data object IncomingPotions : Toggle
        data object MobBuckets : Toggle
    }

    /** A toggle placed at (x, y); its state indicator goes at (x, y + 1). */
    data class Placed(val toggle: Toggle, val x: Int, val y: Int)

    /** Explanation item at the top centre of the toggle and blocked-player pages. */
    const val GUIDE_X = 4
    const val GUIDE_Y = 0

    // Footer slots (row 5).
    const val PREVIOUS_X = 0
    const val FLAGS_X = 2
    const val EFFECTS_X = 3
    /** Page number, or "back to allied guilds" on a single guild's page. */
    const val MIDDLE_X = 4
    const val BLACKLIST_X = 5
    const val ALLIES_X = 6
    const val NEXT_X = 8

    /** Effects and allied guilds use rows 0-4. */
    const val GRID_PER_PAGE = 45
    /** Blocked players use rows 1-4; row 0 holds the guide and the add button. */
    const val BLACKLIST_PER_PAGE = 36
    const val BLACKLIST_ADD_X = 4

    private fun cap(c: StallCapability) = Toggle.Capability(c)

    /**
     * Row 1: getting in and trading (left), doors/buttons/levers (right).
     * Row 3: workstations (left); potions on the visitor page, stock/prices on an ally page (right).
     */
    private val TOP = listOf(
        Placed(cap(StallCapability.ENTRY), 1, 1),
        Placed(cap(StallCapability.TRADE), 2, 1),
        Placed(cap(StallCapability.ITEM_PICKUP), 3, 1),
        Placed(cap(StallCapability.DOORS), 5, 1),
        Placed(cap(StallCapability.BUTTONS), 6, 1),
        Placed(cap(StallCapability.LEVERS), 7, 1),
        Placed(cap(StallCapability.ANVIL), 1, 3),
        Placed(cap(StallCapability.LECTERN), 2, 3),
    )

    val visitor: List<Placed> = TOP + listOf(Placed(Toggle.IncomingPotions, 5, 3), Placed(Toggle.MobBuckets, 6, 3))

    val ally: List<Placed> = TOP + listOf(
        Placed(cap(StallCapability.CHESTS), 3, 3),
        Placed(cap(StallCapability.STOCK), 5, 3),
        Placed(cap(StallCapability.PRICES), 6, 3),
    )

    /** Capabilities visitors can be given; owners' privileged ones stay off the visitor page. */
    val visitorCapabilities: Set<StallCapability> = StallCapability.entries.toSet() - StallAccessSettings.PRIVILEGED

    /** Number of pages for [count] entries at [perPage] each (at least one). */
    fun pages(count: Int, perPage: Int): Int = ((count.coerceAtLeast(0) + perPage - 1) / perPage).coerceAtLeast(1)

    /** Slot (x, y) of the [index]th entry on a page whose grid starts at row [firstRow]. */
    fun gridSlot(index: Int, firstRow: Int): Pair<Int, Int> = (index % 9) to (firstRow + index / 9)
}
