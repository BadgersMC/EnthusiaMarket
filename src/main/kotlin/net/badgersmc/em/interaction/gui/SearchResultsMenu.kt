package net.badgersmc.em.interaction.gui

import com.github.stefvanschie.inventoryframework.adventuresupport.ComponentHolder
import com.github.stefvanschie.inventoryframework.gui.GuiItem
import com.github.stefvanschie.inventoryframework.gui.type.ChestGui
import com.github.stefvanschie.inventoryframework.pane.StaticPane
import com.github.stefvanschie.inventoryframework.pane.util.Slot
import net.badgersmc.em.application.ItemStackSerializer
import net.badgersmc.em.application.ShopSearchService.SearchMode
import net.badgersmc.em.domain.shop.PriceTicker
import net.badgersmc.em.domain.shop.Shop
import net.badgersmc.em.domain.shop.SignDirection
import net.badgersmc.em.domain.stall.StallId
import net.badgersmc.em.domain.stall.StallRepository
import net.badgersmc.em.interaction.Menu
import net.badgersmc.em.interaction.blockItemTheft
import net.badgersmc.nexus.i18n.LangService
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import java.util.Locale
import kotlin.math.abs

/** Search results with stock filtering, sorting, and compact structured shop details. */
class SearchResultsMenu(
    private val results: List<Result>,
    private val query: String,
    private val lang: LangService,
    private val stallRepository: StallRepository,
    private val ticker: PriceTicker? = null,
    private val page: Int = 1,
    private val includeOutOfStock: Boolean = false,
    private val sort: Sort = Sort.PRICE_LOW,
    private val mode: SearchMode = SearchMode.ANY,
    private val back: ((Player) -> Unit)? = null,
    private val navigate: ((Player, Shop) -> Unit)? = null,
) : Menu {

    data class Result(val shop: Shop, val matchedMaterial: Material, val nested: Boolean, val track: String? = null)

    enum class Sort { PRICE_LOW, PRICE_HIGH, STOCK_HIGH }

    override fun open(player: Player) {
        open(player, closeOnEmpty = false)
    }

    private fun open(player: Player, closeOnEmpty: Boolean) {
        val visible = sort(filter(results, includeOutOfStock, mode), sort)
        if (visible.isEmpty()) {
            rejectEmpty(player, closeOnEmpty)
            return
        }
        val totalPages = ((visible.size + PER_PAGE - 1) / PER_PAGE).coerceAtLeast(1)
        val current = page.coerceIn(1, totalPages)
        val pageItems = visible.drop((current - 1) * PER_PAGE).take(PER_PAGE)
        val stallNames = stallRepository.findByIds(pageItems.map { StallId(it.shop.stallId) }.distinct())
            .mapValues { it.value.regionId }

        val gui = ChestGui(ROWS, ComponentHolder.of(lang.msg("gui.shop.search.results_title", "query" to query)))
        val pane = StaticPane(9, ROWS)
        addControls(pane, player, current, totalPages, visible)
        addResultIcons(pane, player, pageItems, stallNames)

        gui.addPane(Slot.fromXY(0, 0), pane)
        gui.blockItemTheft()
        gui.show(player)
    }

    private fun rejectEmpty(player: Player, closeOnEmpty: Boolean) {
        // Only an in-menu transition closes the previous results. A new command
        // search must preserve any unrelated inventory the player already has open.
        if (closeOnEmpty) player.closeInventory()
        val message = if (filter(results, true, mode).isEmpty()) {
            "shop.cmd.search.none"
        } else {
            "shop.cmd.search.out_of_stock"
        }
        player.sendMessage(lang.msg(message, "query" to query))
    }

    private fun addResultIcons(
        pane: StaticPane,
        player: Player,
        pageItems: List<Result>,
        stallNames: Map<StallId, String>,
    ) {
        pageItems.forEachIndexed { index, result ->
            val shop = result.shop
            val template = ItemStackSerializer.deserialize(shop.sellItem)
            val icon = template?.clone() ?: ItemStack(Material.CHEST)
            val meta = icon.itemMeta ?: return@forEachIndexed
            val owner = Bukkit.getOfflinePlayer(shop.owner).name ?: langText("gui.shop.search.unknown")
            val stall = stallNames[StallId(shop.stallId)] ?: shop.stallId
            val trades = ShopDisplay.tradesAvailable(shop)
            val buying = !shop.adminShop && shop.direction == SignDirection.BUY
            meta.displayName(lang.msg(resultStatusKey(buying, trades), "item" to (result.track ?: pretty(result.matchedMaterial))))
            val lore = mutableListOf(
                lang.msg("gui.shop.search.location_heading"),
                lang.msg("gui.shop.search.coordinates", "x" to shop.signX, "y" to shop.signY, "z" to shop.signZ),
                Component.empty(),
                lang.msg("gui.shop.search.owner", "owner" to owner),
                lang.msg("gui.shop.search.stall", "stall" to stall),
                lang.msg("gui.shop.search.price", "cost" to shop.costAmount, "amount" to shop.sellAmount),
                availabilityLore(buying, trades),
                lang.msg("gui.shop.search.direction", "direction" to ShopDisplay.directionLabel(shop.direction)),
            )
            if (buying && shop.buyLimit > 0) {
                lore += lang.msg("gui.shop.edit.buy_limit", "limit" to shop.buyLimit)
            }
            if (result.nested) lore += lang.msg("gui.shop.search.contains", "item" to (result.track ?: pretty(result.matchedMaterial)))
            lore += Component.empty()
            if (navigate != null) lore += lang.msg(if (player.hasPermission(ADMIN_PERMISSION)) {
                "finder_trail.click_staff"
            } else {
                "finder_trail.click_player"
            })
            lore += lang.msg(if (player.hasPermission(ADMIN_PERMISSION)) {
                "gui.shop.search.click_teleport"
            } else {
                "gui.shop.search.click_location"
            })
            meta.lore(lore.map(::plainStyle))
            icon.itemMeta = meta
            pane.addItem(GuiItem(icon) { event ->
                selectResult(player, shop, event)
            }, index % 9, RESULTS_START_ROW + index / 9)
        }
    }

    private fun resultStatusKey(buying: Boolean, trades: Int) = when {
        buying -> "gui.shop.search.buying"
        trades > 0 -> "gui.shop.search.in_stock"
        else -> "gui.shop.search.out_of_stock"
    }

    private fun availabilityLore(buying: Boolean, trades: Int): Component {
        if (buying) return lang.msg("gui.shop.search.buy_availability")
        val stock = if (trades == Int.MAX_VALUE) langText("gui.shop.search.unlimited") else trades.toString()
        return lang.msg("gui.shop.search.stock", "stock" to stock)
    }

    private fun selectResult(player: Player, shop: Shop, event: org.bukkit.event.inventory.InventoryClickEvent) {
        event.isCancelled = true
        player.closeInventory()
        if (navigate != null && (!player.hasPermission(ADMIN_PERMISSION) || event.isShiftClick)) {
            navigate.invoke(player, shop)
        }
        reportDestination(player, shop, event.isShiftClick)
    }

    private fun reportDestination(player: Player, shop: Shop, shiftClick: Boolean) {
        val teleport = player.hasPermission(ADMIN_PERMISSION) && (navigate == null || !shiftClick)
        val world = if (teleport) Bukkit.getWorld(shop.signWorld) else null
        if (world != null) {
            player.teleport(Location(world, shop.signX + 0.5, shop.signY.toDouble(), shop.signZ + 0.5,
                player.location.yaw, player.location.pitch))
            player.sendMessage(lang.msg("gui.shop.search.teleported", "world" to shop.signWorld,
                "x" to shop.signX, "y" to shop.signY, "z" to shop.signZ))
        } else {
            player.sendMessage(lang.msg("gui.shop.search.clicked", "world" to shop.signWorld,
                "x" to shop.signX, "y" to shop.signY, "z" to shop.signZ))
        }
    }

    private fun addControls(pane: StaticPane, player: Player, current: Int, totalPages: Int, visible: List<Result>) {
        addControlFillers(pane)
        pane.addItem(GuiItem(named(Material.COMPARATOR, lang.msg("gui.shop.search.sort_name"), listOf(
            lang.msg("gui.shop.search.sort_selected", "sort" to langText(sort.langKey)),
            lang.msg("gui.shop.search.sort_click"),
        ))) {
            it.isCancelled = true
            copy(page = 1, sort = sort.next()).open(player, closeOnEmpty = true)
        }, 1, 0)
        val filterMaterial = if (includeOutOfStock) Material.LIME_DYE else Material.GRAY_DYE
        pane.addItem(GuiItem(named(filterMaterial, lang.msg("gui.shop.search.stock_filter_name"), listOf(
            lang.msg(if (includeOutOfStock) "gui.shop.search.stock_filter_on" else "gui.shop.search.stock_filter_off"),
            lang.msg("gui.shop.search.stock_filter_click"),
        ))) {
            it.isCancelled = true
            copy(page = 1, includeOutOfStock = !includeOutOfStock).open(player, closeOnEmpty = true)
        }, 3, 0)
        pane.addItem(GuiItem(named(Material.HOPPER, lang.msg("gui.shop.search.direction_filter_name"), listOf(
            lang.msg("gui.shop.search.direction_filter_selected", "mode" to langText(mode.langKey)),
            lang.msg("gui.shop.search.direction_filter_click"),
        ))) {
            it.isCancelled = true
            val next = generateSequence(mode.next()) { it.next() }
                .take(SearchMode.entries.size)
                .first { filter(results, includeOutOfStock, it).isNotEmpty() }
            copy(page = 1, mode = next).open(player, closeOnEmpty = true)
        }, 4, 0)
        pane.addItem(GuiItem(tickerIcon(visible.map { it.shop })) { it.isCancelled = true }, 5, 0)
        pane.addItem(GuiItem(named(Material.BARRIER, lang.msg("gui.shop.search.close"))) {
            it.isCancelled = true
            player.closeInventory()
        }, 7, 0)
        if (current > 1) pane.addItem(GuiItem(named(Material.ARROW, lang.msg("gui.shop.search.prev"))) {
            it.isCancelled = true
            copy(page = current - 1).open(player)
        }, 2, ROWS - 1)
        pane.addItem(GuiItem(named(Material.PAPER, lang.msg("gui.shop.search.page",
            "page" to current, "pages" to totalPages, "count" to visible.size))) { it.isCancelled = true }, 4, ROWS - 1)
        if (current < totalPages) pane.addItem(GuiItem(named(Material.ARROW, lang.msg("gui.shop.search.next"))) {
            it.isCancelled = true
            copy(page = current + 1).open(player)
        }, 6, ROWS - 1)
    }

    private fun addControlFillers(pane: StaticPane) {
        val filler = GuiItem(ItemStack(Material.GRAY_STAINED_GLASS_PANE)) { it.isCancelled = true }
        listOf(0, 2, 6, 8).forEach { pane.addItem(filler, it, 0) }
        if (back == null) pane.addItem(filler, 0, ROWS - 1)
        else pane.addItem(GuiItem(named(Material.BOOK, Component.text("Market Directory", net.badgersmc.em.interaction.MarketText.gold))) {
            it.isCancelled = true
            back.invoke(it.whoClicked as Player)
        }, 0, ROWS - 1)
        listOf(1, 3, 5, 7, 8).forEach { pane.addItem(filler, it, ROWS - 1) }
    }

    private fun copy(
        page: Int = this.page,
        includeOutOfStock: Boolean = this.includeOutOfStock,
        sort: Sort = this.sort,
        mode: SearchMode = this.mode,
    ) = SearchResultsMenu(results, query, lang, stallRepository, ticker, page, includeOutOfStock, sort, mode, back, navigate)

    private fun tickerIcon(shops: List<Shop>): ItemStack {
        val lore = mutableListOf<Component>()
        if (ticker != null) {
            lore += lang.msg("gui.shop.search.ticker_lore_avg", "avg" to "%,.1f".format(ticker.avgPrice),
                "count" to ticker.sampleCount)
            lore += changeLine("24h", ticker.change24h)
            lore += changeLine("7d", ticker.change7d)
            lore += changeLine("30d", ticker.change30d)
        } else {
            if (shops.isNotEmpty()) {
                val average = shops.sumOf { unitPrice(it) } / shops.size
                lore += lang.msg("gui.shop.search.ticker_lore_listing", "avg" to "%,.1f".format(average),
                    "count" to shops.size)
            }
            lore += lang.msg("gui.shop.search.ticker_lore_no_data")
        }
        return named(Material.GREEN_DYE, lang.msg("gui.shop.search.ticker_name"), lore)
    }

    private fun changeLine(label: String, percent: Double?): Component {
        if (percent == null) return lang.msg("gui.shop.search.ticker_lore_no_change", "label" to label)
        val key = when { percent > 0.1 -> "gui.shop.search.ticker_lore_up"; percent < -0.1 ->
            "gui.shop.search.ticker_lore_down"; else -> "gui.shop.search.ticker_lore_flat" }
        return lang.msg(key, "label" to label, "change" to "%.1f".format(abs(percent)))
    }

    private fun named(material: Material, name: Component, lore: List<Component> = emptyList()): ItemStack =
        ItemStack(material).also { item -> item.itemMeta = item.itemMeta?.also { meta ->
            meta.displayName(plainStyle(name)); meta.lore(lore.map(::plainStyle))
        } }

    private fun langText(key: String): String {
        return net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(lang.msg(key))
    }

    companion object {
        @JvmOverloads
        fun filter(results: List<Result>, includeOutOfStock: Boolean, mode: SearchMode = SearchMode.ANY): List<Result> =
            results.filter { mode.includes(it.shop.direction) &&
                (includeOutOfStock || ShopDisplay.tradesAvailable(it.shop) > 0) }

        fun sort(results: List<Result>, sort: Sort): List<Result> = when (sort) {
            Sort.PRICE_LOW -> results.sortedBy { unitPrice(it.shop) }
            Sort.PRICE_HIGH -> results.sortedByDescending { unitPrice(it.shop) }
            Sort.STOCK_HIGH -> results.sortedByDescending { ShopDisplay.tradesAvailable(it.shop) }
        }

        private fun unitPrice(shop: Shop): Double = shop.costAmount.toDouble() / shop.sellAmount.coerceAtLeast(1)
        private fun pretty(material: Material): String = material.name.lowercase(Locale.ROOT).split('_')
            .joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
        private val Sort.langKey: String get() = when (this) {
            Sort.PRICE_LOW -> "gui.shop.search.sort_price_low"
            Sort.PRICE_HIGH -> "gui.shop.search.sort_price_high"
            Sort.STOCK_HIGH -> "gui.shop.search.sort_stock_high"
        }
        private fun Sort.next(): Sort = Sort.values()[(ordinal + 1) % Sort.values().size]
        private val SearchMode.langKey: String get() = when (this) {
            SearchMode.ANY -> "gui.shop.search.direction_any"
            SearchMode.SELL -> "gui.shop.search.direction_sell"
            SearchMode.BUY -> "gui.shop.search.direction_buy"
        }
        private const val ADMIN_PERMISSION = "enthusiamarket.admin.shop"
        private const val ROWS = 6
        private const val RESULTS_START_ROW = 1
        private const val PER_PAGE = 36
    }
}

private fun plainStyle(component: Component): Component {
    return component.decoration(TextDecoration.ITALIC, false)
}
