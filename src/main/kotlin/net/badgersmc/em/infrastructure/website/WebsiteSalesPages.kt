package net.badgersmc.em.infrastructure.website

import net.badgersmc.em.domain.shop.WebsitePublicSale
import net.badgersmc.em.domain.shop.WebsitePublicSalePage
import net.badgersmc.em.domain.shop.WebsitePublicSaleReader
import java.time.Instant
import java.util.UUID

/** The same generation-bound, public projection is used by pull and push. */
internal class WebsiteSalesPages(
    private val generation: () -> UUID,
    private val reader: WebsitePublicSaleReader,
    private val coverage: () -> Pair<Instant, Instant>?,
) {
    fun read(after: Long, expected: UUID): Map<String, Any?>? {
        val window = runCatching { coverage() }.getOrNull()
        val page = reader.readAfter(after)
        validatePage(page, after)
        val items = page.items.map(::salePayload)
        if (generation() != expected) return null
        return mapOf("protocol" to 2, "generation" to expected.toString(), "items" to items, "complete" to false,
            "nextCursor" to page.nextCursor?.toString(), "checkpointCursor" to page.checkpointCursor.toString(),
            "awardCoverage" to verifiedWindow(page, window))
    }

    private fun verifiedWindow(page: WebsitePublicSalePage, window: Pair<Instant, Instant>?): Map<String, String>? {
        if (window == null || page.nextCursor != null) return null
        if (runCatching { coverage()?.first }.getOrNull() != window.first) return null
        return mapOf("from" to window.first.toString(), "through" to window.second.toString())
    }

    private fun validatePage(page: WebsitePublicSalePage, after: Long) {
        require(page.items.size <= 250 && page.checkpointCursor >= after)
        require(page.items.zipWithNext().all { (left, right) -> left.id < right.id })
        require(page.items.all { it.id > after && it.id <= page.checkpointCursor })
        require(page.checkpointCursor == (page.items.lastOrNull()?.id ?: after))
        require(page.nextCursor == null || page.nextCursor == page.checkpointCursor)
    }

    private fun salePayload(sale: WebsitePublicSale): Map<String, Any?> {
        require(sale.quantity in 1..1_000_000_000 && sale.gold in 1..1_000_000_000_000L)
        require(sale.stall.matches(Regex("[A-Za-z0-9_.:-]{1,80}")) && sale.item.matches(Regex("[a-z0-9_]{1,80}")))
        require(sale.guild.length <= 80)
        return mapOf("id" to "market-${sale.recordingId}", "stall" to sale.stall, "guild" to sale.guild,
            "item" to sale.item, "quantity" to sale.quantity, "gold" to sale.gold,
            "occurredAt" to Instant.ofEpochMilli(sale.occurredAt).toString(), "direction" to "SELL", "currency" to "RAW_GOLD",
            "awardOwner" to sale.awardOwner?.let {
                mapOf("id" to it.id.toString(), "name" to it.name, "representative" to it.representative.toString())
            })
    }
}
