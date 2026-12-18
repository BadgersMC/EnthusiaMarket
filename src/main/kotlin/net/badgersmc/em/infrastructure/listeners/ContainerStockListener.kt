package net.badgersmc.em.infrastructure.listeners

import net.badgersmc.em.application.ItemStackMatch
import net.badgersmc.em.application.stockBatchSize
import net.badgersmc.em.application.ItemStackSerializer
import net.badgersmc.em.application.ShopSignRenderer
import net.badgersmc.em.interaction.linesForItem
import net.badgersmc.em.domain.shop.Shop
import net.badgersmc.em.domain.shop.ShopRepository
import net.badgersmc.em.domain.shop.SignDirection
import net.badgersmc.em.events.PostShopTransactionEvent
import net.badgersmc.em.events.ShopStockDepletedEvent
import net.badgersmc.nexus.i18n.LangService
import net.badgersmc.nexus.annotations.Component
import net.badgersmc.nexus.paper.listeners.Listener
import org.bukkit.Bukkit
import org.bukkit.block.Container
import org.bukkit.block.Sign
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.inventory.Inventory
import java.util.concurrent.ConcurrentHashMap
import java.util.logging.Logger

/**
 * Keeps shop sign stock text in sync with linked container inventories.
 *
 * **Trade path** — [onTransaction] fires after every successful [PostShopTransactionEvent]:
 * recomputes raw stock, stages the DB write for the next timer flush, and updates the sign.
 *
 * **Timer path** — [refreshTick] visits up to 50 shops over four ticks. Flushes batched stock writes to
 * SQLite at cycle end. This catches stock drift from shift-click, hopper, or
 * other-plugin inventory mutations without needing per-event listeners.
 */
@Listener
@Component
class ContainerStockListener(
    private val shopRepository: ShopRepository,
    private val lang: LangService,
    private val accounting: GuildStockAccounting? = null
) : org.bukkit.event.Listener {

    /** shopId → last observed raw stock, independent of whether the sign was writable. */
    private val lastRawStock: MutableMap<Long, Int> = mutableMapOf()
    private val lastRenderedShop: MutableMap<Long, Shop> = mutableMapOf()
    private val signRenderer = ShopSignRenderer()
    private var previouslyDepletedShops: MutableSet<Long> = mutableSetOf()

    private val log = Logger.getLogger(ContainerStockListener::class.java.name)

    /** shopId → pending raw stock to flush to DB on next timer tick. */
    private val dirtyStock: ConcurrentHashMap<Long, Int> = ConcurrentHashMap()

    // ── Trade path ──────────────────────────────────────────────────────

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onTransaction(event: PostShopTransactionEvent) {
        val shop = shopRepository.findById(event.shopId) ?: return
        val inventory = liveContainerInventory(shop) ?: return
        val rawStock = rawStockOf(inventory, shop)
        if (event.direction == SignDirection.SELL) accounting?.sale(shop, event, rawStock)
        else accounting?.stock(shop, rawStock, rawStock, null)
        val trades = rawStock / shop.sellAmount.coerceAtLeast(1)
        lastRawStock[shop.id] = rawStock
        // Defer DB write — flushed in batch on the next timer tick (PERF-5).
        dirtyStock[shop.id] = rawStock
        trackDepletion(shop, trades)
        loadedSign(shop)?.let { updateSignStock(it, shop.copy(stockCount = rawStock), trades) }
    }

    // ── Timer path (called from EnthusiaMarket.onEnable every tick) ─────

    /** Shops per tick for incremental refresh (scales to 1000+ shops). */
    private var cursor = 0
    private var phase = 0

    fun refreshTick() {
        val current = phase
        phase = (phase + 1) % 4
        // Small and empty markets must not re-query the repository four times as often.
        if (current == 0 || cursor != 0) refreshBatch(stockBatchSize(current))
    }
    /** Cached shop list — refreshed once per full cycle to avoid querying the
     *  DB every tick for the same data. Invalidation is triggered by cursor
     *  wrap (cycle end) so new shops are picked up within one full cycle. */
    private var cachedShops: List<Shop> = emptyList()

    fun accountingCandidates(): List<Shop> = cachedShops

    /** Recompute stock for a batch of shops and flush on cycle completion. */
    fun refreshBatch(batchSize: Int = 50) {
        // Only re-query the full shop list at cycle start — not every tick.
        if (cachedShops.isEmpty() || cursor == 0) {
            cachedShops = shopRepository.all().toList()
        }
        val shops = cachedShops
        if (shops.isEmpty()) return
        val end = (cursor + batchSize).coerceAtMost(shops.size)
        val started = System.nanoTime()
        while (cursor < end) {
            val i = cursor++

            try {
                val shop = shops[i]
                liveContainerInventory(shop)?.let { refreshOne(shop, it) }
            } catch (e: Exception) {
                log.warning("Stock refresh failed for shop ${shops[i].id}: ${e.message}")
            }
            if (System.nanoTime() - started >= 2_000_000L) break
        }
        if (cursor >= shops.size) cursor = 0
        if (cursor == 0) flushDirtyStock()  // full cycle complete → persist
    }

    /** Recompute stock for every shop whose container chunk is loaded (admin resync). */
    fun refreshAllSigns() {
        for (shop in shopRepository.all()) {
            val inventory = liveContainerInventory(shop) ?: continue
            refreshOne(shop, inventory)
        }
        flushDirtyStock()
    }

    /** Recompute + persist + sign-update for a single shop whose inventory is known to be loaded. */
    private fun refreshOne(shop: Shop, inventory: Inventory) {
        val rawStock = rawStockOf(inventory, shop)
        val trades = rawStock / shop.sellAmount.coerceAtLeast(1)
        if (lastRawStock[shop.id] != rawStock) {
            accounting?.stock(shop, rawStock, rawStock, null)
            lastRawStock[shop.id] = rawStock
            dirtyStock[shop.id] = rawStock
            trackDepletion(shop, trades)
        }

        // A successful count does not guarantee the sign chunk or write was available.
        val snapshot = shop.copy(stockCount = rawStock)
        if (lastRenderedShop[shop.id] != snapshot) {
            loadedSign(shop)?.let { updateSignStock(it, snapshot, trades) }
        }
    }

    /** Flush all batched [dirtyStock] writes to SQLite in a single batch (PERF-5).
     *  Drains entries atomically so concurrent writes from [onTransaction] during
     *  flushing are preserved for the next cycle. */
    private fun flushDirtyStock() {
        if (dirtyStock.isEmpty()) return
        val batch = HashMap<Long, Int>()
        val iter = dirtyStock.entries.iterator()
        while (iter.hasNext()) {
            val (id, stock) = iter.next()
            batch[id] = stock
            iter.remove()
        }
        if (batch.isNotEmpty()) shopRepository.updateStockBatch(batch)
    }

    // ── Helpers ─────────────────────────────────────────────────────────

    /** Returns the LIVE inventory of the shop's container, bypassing the
     *  [org.bukkit.block.Block.getState] snapshot cache. Shift-click, hopper,
     *  and other inventory mutations update the underlying NMS tile entity
     *  but not the Bukkit [org.bukkit.block.BlockState] cache, causing the
     *  timer path to read stale contents.
     *
     *  PERF-5: material check before [block.state] avoids unnecessary
     *  snapshot creation for non-container block types. */
    private fun liveContainerInventory(shop: Shop): Inventory? {
        val world = Bukkit.getWorld(shop.containerWorld) ?: return null
        if (!world.isChunkLoaded(shop.containerX shr 4, shop.containerZ shr 4)) return null
        val block = world.getBlockAt(shop.containerX, shop.containerY, shop.containerZ)

        // getState(false) sets DISABLE_SNAPSHOT_TL so the state wraps the LIVE tile
        // entity — no NBT round-trip (spark #1: block.state snapshot was ~50% server
        // thread at ~300 shops; CraftChest.<init> → createSnapshot() → loadAllItems()
        // decode + saveWithFullMetadata() re-encode).
        //
        // IMPORTANT: use state.inventory, NOT blockInventory.holder. Inventory.getHolder()
        // → BlockEntity.getOwner() → CraftBlock.getState() recreates the snapshot
        // (spark #2: 33% server thread). CraftChest.getInventory() already merges
        // double-chest halves internally (ChestBlock.getMenuProvider → DoubleInventory →
        // CraftInventoryDoubleChest), so no holder lookup is needed.
        //
        // Type-check the STATE (not a material allow-list) so EVERY container type
        // accepted at placement (SignPlaceListener: `attached.state is Container`)
        // and by ContainerTradeService.getContainer() is covered — chests, barrels,
        // shulker boxes, crafter, etc. Non-containers resolve to a plain state and
        // return null cheaply (no snapshot, no NBT).
        return (block.getState(false) as? Container)?.inventory
    }

    private fun rawStockOf(inventory: Inventory, shop: Shop): Int {
        val sellStack = ItemStackSerializer.deserialize(shop.sellItem) ?: return 0
        return ItemStackMatch.countStock(inventory, sellStack)
    }

    /** The shop's sign block state, or null if the sign chunk isn't loaded.
     *  The [isChunkLoaded] guard is mandatory — [org.bukkit.World.getBlockAt] force-loads.
     *  Uses [Block.getState](false) (live tile entity) — no NBT snapshot per cycle
     *  (same spark fix as [liveContainerInventory]). */
    private fun loadedSign(shop: Shop): Sign? {
        val world = Bukkit.getWorld(shop.signWorld) ?: return null
        if (!world.isChunkLoaded(shop.signX shr 4, shop.signZ shr 4)) return null
        return world.getBlockAt(shop.signX, shop.signY, shop.signZ)
            .getState(false) as? Sign
    }

    /** PERF-5: no-physics update — sign text change doesn't need block physics recalculation. */
    private fun updateSignStock(state: Sign, shop: Shop, trades: Int) {
        val item = ItemStackSerializer.deserialize(shop.sellItem)
        val cost = if (shop.direction == SignDirection.TRADE) {
            val costItem = ItemStackSerializer.deserialize(shop.costItem)
            "${shop.costAmount} ${costItem?.type?.name?.lowercase() ?: "item"}"
        } else shop.costAmount.toString()
        val header = if (shop.direction == SignDirection.SELL) {
            lang.msg(if (trades == 0) "sign_header.sell_out" else "sign_header.sell")
        } else null
        signRenderer.linesForItem(shop.direction, item, shop.sellAmount, cost, fallback = "item", headerOverride = header)
            .take(3).forEachIndexed { index, line -> state.line(index, line) }
        state.line(3, lang.msg("container_sign.stock_line", "trades" to trades))
        if (state.update(false)) lastRenderedShop[shop.id] = shop
    }

    private fun trackDepletion(shop: Shop, trades: Int) {
        if (trades == 0) {
            if (shop.id !in previouslyDepletedShops) {
                previouslyDepletedShops.add(shop.id)
                Bukkit.getPluginManager().callEvent(ShopStockDepletedEvent(shop.owner))
            }
        } else {
            previouslyDepletedShops.remove(shop.id)
        }
    }
}
