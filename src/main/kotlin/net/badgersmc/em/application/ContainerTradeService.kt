package net.badgersmc.em.application

import net.badgersmc.em.domain.ports.EconomyProvider
import net.badgersmc.em.domain.ports.GuildProvider
import net.badgersmc.em.domain.ports.WeeklyPlayerNames
import net.badgersmc.em.domain.shop.Shop
import net.badgersmc.em.domain.stall.OwnerType
import net.badgersmc.em.domain.guild.tradePolicyScope
import net.badgersmc.em.domain.stall.StallId
import net.badgersmc.em.domain.stall.StallRepository
import net.badgersmc.em.domain.stall.StallState
import net.badgersmc.nexus.annotations.Service
import org.bukkit.Bukkit
import org.bukkit.block.Container
import org.bukkit.entity.Player
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import java.util.UUID
import java.util.logging.Logger
import kotlin.math.roundToLong

sealed class ContainerTradeResult {
    data class Success(val message: String) : ContainerTradeResult()
    data class Failure(val reason: String) : ContainerTradeResult()
    data class CompensationFailed(val error: String, val compensation: String) : ContainerTradeResult()
}

internal data class TransactionEventData(
    val player: Player,
    val ownerUuid: UUID,
    val item: ItemStack,
    val quantity: Int,
    val cost: Long,
    val shopId: Long,
    val direction: net.badgersmc.em.domain.shop.SignDirection,
    val guildId: UUID? = null,
    val stallId: String? = null,
    val publicCashEligible: Boolean = false,
    val awardOwner: net.badgersmc.em.domain.shop.SaleAwardOwner? = null,
    val awardCaptureIncomplete: Boolean = false,
)

private data class TradeContext(
    val ownerUuid: UUID,
    val guildId: UUID?,
    val player: Player,
    val containerInv: Inventory,
    val ownerType: OwnerType,
    val stallOwnerId: UUID?,
    val policyScope: String?,
)

/**
 * Executes buy/sell trades against container-linked shops.
 *
 * Handles item transfers between player inventory and container,
 * with economy integration for both personal and guild shops.
 */
@Service
@Suppress("TooManyFunctions")
open class ContainerTradeService(
    private val stallRepository: StallRepository,
    private val economy: EconomyProvider,
    private val guildProvider: GuildProvider?,
    private val tradePolicy: GuildTradePolicyService? = null,
    private val shopVault: ShopVaultService? = null,
    private val stallAccess: net.badgersmc.em.domain.ports.StallAccessPolicy = net.badgersmc.em.domain.ports.StallAccessPolicy.Open,
    private val saleRewards: net.badgersmc.em.domain.ports.GuildSaleRewards? = null,
    private val shopRepository: net.badgersmc.em.domain.shop.ShopRepository,
    private val weeklyPlayerNames: WeeklyPlayerNames = WeeklyPlayerNames { Bukkit.getOfflinePlayer(it).name },
) {
    private val log = Logger.getLogger(ContainerTradeService::class.java.name)
    private val compensationAlerts = CompensationAlertService()

    fun offerIsCurrent(offer: Shop): Boolean {
        val current = shopRepository.findById(offer.id) ?: return false
        return current == offer.copy(stockCount = current.stockCount, trusted = current.trusted,
            hopperAllowIn = current.hopperAllowIn, hopperAllowOut = current.hopperAllowOut,
            searchEnabled = current.searchEnabled)
    }

    fun priceFactor(shop: Shop, actor: UUID): Double {
        if (shop.direction == net.badgersmc.em.domain.shop.SignDirection.TRADE) return 1.0
        val scope = resolveStall(shop)?.tradePolicyScope() ?: return 1.0
        val stance = tradePolicy?.stanceFor(scope, actor, shop.direction)
        return (stance as? GuildTradePolicyService.TradeStance.Allowed)?.factor ?: 1.0
    }

    /** Read-only balance lookup for purchase-menu affordability previews. */
    fun balanceOf(playerUuid: UUID): Long = economy.balance(playerUuid)

    /** Current stock for menu previews; trade execution still performs its own checks. */
    fun availableTrades(shop: Shop): Int {
        if (unlimitedPreviewStock(shop)) return Int.MAX_VALUE
        if (shop.sellAmount <= 0) return 0
        val item = deserializeStack(shop.sellItem) ?: return 0
        val container = getContainer(shop) ?: return 0
        if (shop.direction == net.badgersmc.em.domain.shop.SignDirection.BUY) {
            return remainingBuyTrades(shop, container.inventory, item)
        }
        return ItemStackMatch.countStock(container.inventory, item) / shop.sellAmount
    }

    private fun unlimitedPreviewStock(shop: Shop): Boolean =
        shop.adminShop || (shop.direction == net.badgersmc.em.domain.shop.SignDirection.BUY && shop.buyLimit == 0)

    private fun remainingBuyTrades(shop: Shop, inventory: Inventory, item: ItemStack): Int {
        if (shop.buyLimit == 0 || shop.adminShop) return Int.MAX_VALUE
        val held = ItemStackMatch.countSimilar(inventory, item)
        return (shop.buyLimit - held).coerceAtLeast(0) / shop.sellAmount
    }

    fun executeBuy(shop: Shop, playerUuid: UUID): ContainerTradeResult =
        executeBuyBatch(shop, playerUuid, 1)

    /** Batch variant: executes [quantity] buy trades in a single atomic operation. */
    fun executeBuyBatch(shop: Shop, playerUuid: UUID, quantity: Int): ContainerTradeResult {
        if (quantity <= 0) return logFail(playerUuid, shop.id, "buy", "invalid quantity")
        if (shop.frozen) return logFail(playerUuid, shop.id, "buy", "frozen")
        if (!shop.adminShop && !stallAccess.allows(shop.stallId, playerUuid, net.badgersmc.em.domain.stall.StallCapability.TRADE)) return logFail(playerUuid, shop.id, "trade", "Stall trading access denied")
        if (shop.sellAmount <= 0 || shop.costAmount <= 0) return logFail(playerUuid, shop.id, "buy", "invalid amounts")
        val preconditions = buyPreconditions(shop, playerUuid)
        if (preconditions.result != null) return logFail(playerUuid, shop.id, "buy", preconditions.result!!.reason)
        val scaledCost = try {
            Math.multiplyExact(shop.costAmount.toLong(), quantity.toLong())
        } catch (_: ArithmeticException) {
            return logFail(playerUuid, shop.id, "buy", "trade overflow")
        }
        val (effectiveCost, policyFailure) = resolveEffectiveCost(shop, playerUuid, scaledCost, preconditions.ctx!!.policyScope)
        if (policyFailure != null) return policyFailure
        if (!canAffordShopCost(preconditions.ctx!!.guildId, shop.owner, effectiveCost)) {
            return guildPaymentFailure(preconditions.ctx!!.guildId, "Shop can't afford this")
        }
        return executeBuyTransaction(shop, preconditions.ctx!!, preconditions.sellStack!!, effectiveCost, quantity)
            .logFail(playerUuid, shop.id, "buy")
    }

    private data class BuyPreconditions(
        val ctx: TradeContext? = null,
        val sellStack: ItemStack? = null,
        val result: ContainerTradeResult.Failure? = null
    )

    private fun buyPreconditions(shop: Shop, playerUuid: UUID): BuyPreconditions {
        val stall = resolveStall(shop)
            ?: return BuyPreconditions(result = ContainerTradeResult.Failure("Stall not found"))
        if (stall.state == StallState.GRACE)
            return BuyPreconditions(result = ContainerTradeResult.Failure("Stall rent is overdue — owner must pay before trades resume"))
        val (player, sellStack) = resolvePlayerAndSellStack(shop, playerUuid)
            ?: return BuyPreconditions(result = ContainerTradeResult.Failure("Invalid item"))
        if (!inventoryHasAtLeast(player.inventory, sellStack, shop.sellAmount))
            return BuyPreconditions(result = ContainerTradeResult.Failure("You don't have the items to sell"))
        val container = getContainer(shop)
            ?: return BuyPreconditions(result = ContainerTradeResult.Failure("Container missing"))
        return BuyPreconditions(TradeContext(shop.owner, resolveGuildUuid(stall), player, container.inventory, stall.owner.type, ownerUuid(stall), stall.tradePolicyScope()), sellStack)
    }

    private fun executeBuyTransaction(
        shop: Shop,
        ctx: TradeContext,
        sellStack: ItemStack,
        effectiveCost: Long,
        quantity: Int = 1,
    ): ContainerTradeResult {
        val totalAmount = try {
            Math.multiplyExact(shop.sellAmount, quantity)
        } catch (_: ArithmeticException) {
            return ContainerTradeResult.Failure("Trade quantity overflow")
        }
        if (quantity > remainingBuyTrades(shop, ctx.containerInv, sellStack)) {
            return ContainerTradeResult.Failure("This purchase would exceed the shop's buy limit")
        }
        val scaledStack = sellStack.clone().apply { amount = totalAmount }
        val result = transferSimilar(ctx.player.inventory, ctx.containerInv, sellStack, totalAmount)
        return when (result) {
            is TransferResult.Success -> processBuyPayment(shop, ctx, scaledStack, effectiveCost, result.delivery)
            is TransferResult.SourceFailure -> inventoryFailure(ctx.player, "Not enough items in inventory", result.restored)
            is TransferResult.DestFull -> inventoryFailure(ctx.player, "Container is full", result.restored)
        }
    }

    /** Handles payment flow: withdraw from shop owner → deposit to player. */
    private fun processBuyPayment(
        shop: Shop, ctx: TradeContext, sellStack: ItemStack, cost: Long, delivery: InventoryTradeDelivery.Result,
    ): ContainerTradeResult {
        val guildId = ctx.guildId
        if (cost > 0L) {
            if (!withdrawFromShop(guildId, ctx.ownerUuid, cost, ctx.player.name)) {
                return buyPaymentWithdrawFailed(ctx, delivery, guildId)
            }
            if (!economy.deposit(ctx.player.uniqueId, cost)) {
                return buyPaymentDepositFailed(ctx, delivery, guildId, cost)
            }
        }
        publishShopTransaction(TransactionEventData(ctx.player, ctx.ownerUuid, sellStack, sellStack.amount, cost, shop.id, shop.direction, ctx.guildId, shop.stallId))
        return ContainerTradeResult.Success("Sold ${sellStack.amount}x for $cost")
    }

    private fun buyPaymentWithdrawFailed(ctx: TradeContext, delivery: InventoryTradeDelivery.Result, guildId: UUID?): ContainerTradeResult {
        val returned = rollbackBuyItems(ctx, delivery)
        return ContainerTradeResult.CompensationFailed(
            error = guildPaymentFailure(guildId, "Owner payment failed").reason,
            compensation = if (returned) "Item returned" else "Item return failed — contact staff"
        )
    }

    private fun buyPaymentDepositFailed(
        ctx: TradeContext, delivery: InventoryTradeDelivery.Result, guildId: UUID?, cost: Long,
    ): ContainerTradeResult {
        val refunded = refundShop(guildId, ctx.ownerUuid, cost, ctx.player.name)
        val returned = rollbackBuyItems(ctx, delivery)
        return ContainerTradeResult.CompensationFailed(
            error = "Player deposit failed",
            compensation = when {
                !returned -> "Item return failed — contact staff"
                !refunded -> "Partial rollback — shop refund failed"
                else -> "Full rollback"
            }
        )
    }

    fun executeSell(shop: Shop, playerUuid: UUID): ContainerTradeResult =
        executeSellBatch(shop, playerUuid, 1)

    /** Batch variant: executes [quantity] sell trades in a single atomic operation. */
    fun executeSellBatch(shop: Shop, playerUuid: UUID, quantity: Int): ContainerTradeResult {
        if (quantity <= 0) return logFail(playerUuid, shop.id, "sell", "invalid quantity")
        if (shop.frozen) return logFail(playerUuid, shop.id, "sell", "frozen")
        if (!shop.adminShop && !stallAccess.allows(shop.stallId, playerUuid, net.badgersmc.em.domain.stall.StallCapability.TRADE)) return logFail(playerUuid, shop.id, "trade", "Stall trading access denied")
        if (shop.sellAmount <= 0 || shop.costAmount <= 0) return logFail(playerUuid, shop.id, "sell", "invalid amounts")
        val preconditions = sellPreconditions(shop, playerUuid)
        if (preconditions.result != null) return logFail(playerUuid, shop.id, "sell", preconditions.result!!.reason)
        return executeSellTransaction(shop, playerUuid, preconditions.ctx!!, preconditions.sellStack!!, quantity)
            .logFail(playerUuid, shop.id, "sell")
    }

    /**
     * Executes a barter trade (TRADE direction). Item-for-item exchange between
     * player inventory and container, with economy-based cost bypassed. REQ-298.
     */
    fun executeTrade(shop: Shop, playerUuid: UUID): ContainerTradeResult {
        if (shop.frozen) return logFail(playerUuid, shop.id, "trade", "frozen")
        if (!shop.adminShop && !stallAccess.allows(shop.stallId, playerUuid, net.badgersmc.em.domain.stall.StallCapability.TRADE)) return logFail(playerUuid, shop.id, "trade", "Stall trading access denied")
        if (shop.sellAmount <= 0 || shop.costAmount <= 0) return logFail(playerUuid, shop.id, "trade", "invalid amounts")
        // Barter trades exchange items without economy transactions.
        // Player gives costItem, receives sellItem from the container.
        val preconditions = barterPreconditions(shop, playerUuid)
        if (preconditions.result != null) return logFail(playerUuid, shop.id, "trade", preconditions.result!!.reason)
        val (_, policyFailure) = resolveEffectiveCost(shop, playerUuid, 0L, preconditions.ctx!!.policyScope)
        if (policyFailure != null) return policyFailure
        return executeBarterTransaction(shop, preconditions.ctx!!, preconditions.sellStack!!, preconditions.costStack!!)
            .logFail(playerUuid, shop.id, "trade")
    }

    private data class SellPreconditions(
        val ctx: TradeContext? = null,
        val sellStack: ItemStack? = null,
        val result: ContainerTradeResult.Failure? = null
    )

    private fun sellPreconditions(shop: Shop, playerUuid: UUID): SellPreconditions {
        val stall = resolveStall(shop)
            ?: return SellPreconditions(result = ContainerTradeResult.Failure("Stall not found"))
        if (stall.state == StallState.GRACE)
            return SellPreconditions(result = ContainerTradeResult.Failure("Stall rent is overdue — owner must pay before trades resume"))
        val (player, sellStack) = resolvePlayerAndSellStack(shop, playerUuid)
            ?: return SellPreconditions(result = ContainerTradeResult.Failure("Invalid item"))
        val container = getContainer(shop)
            ?: return SellPreconditions(result = ContainerTradeResult.Failure("Container missing"))
        if (!inventoryHasStock(container.inventory, sellStack, shop.sellAmount))
            return SellPreconditions(result = ContainerTradeResult.Failure("Out of stock"))
        return SellPreconditions(TradeContext(shop.owner, resolveGuildUuid(stall), player, container.inventory, stall.owner.type, ownerUuid(stall), stall.tradePolicyScope()), sellStack)
    }

    @Suppress("ReturnCount", "CyclomaticComplexMethod")
    private fun executeSellTransaction(
        shop: Shop, playerUuid: UUID, ctx: TradeContext, sellStack: ItemStack, quantity: Int = 1
    ): ContainerTradeResult {
        val scaledSell = try {
            Math.multiplyExact(shop.sellAmount, quantity)
        } catch (_: ArithmeticException) {
            return ContainerTradeResult.Failure("Trade quantity overflow")
        }
        val scaledCost = try {
            Math.multiplyExact(shop.costAmount.toLong(), quantity.toLong())
        } catch (_: ArithmeticException) {
            return ContainerTradeResult.Failure("Trade cost overflow")
        }
        val (cost, policyFailure) = resolveEffectiveCost(shop, playerUuid, scaledCost, ctx.policyScope)
        if (policyFailure != null) return policyFailure

        if (!inventoryCanFit(ctx.player.inventory, sellStack, scaledSell)) {
            return ContainerTradeResult.Failure("Inventory full")
        }
        if (economy.balance(playerUuid) < cost) return ContainerTradeResult.Failure("Insufficient funds")

        val intent = try {
            if (ctx.guildId != null && cost > 0 && shop.direction == net.badgersmc.em.domain.shop.SignDirection.SELL) {
                saleRewards?.prepare(ctx.guildId, playerUuid, shop.id)
            } else null
        } catch (e: Exception) {
            log.warning("Guild-shop XP preparation failed for shop ${shop.id}: ${e.javaClass.simpleName}")
            return ContainerTradeResult.Failure("Guild shop rewards are temporarily unavailable — try again later")
        }
        val result = executePaidSell(playerUuid, ctx, SaleOrder(sellStack, scaledSell, cost))
        if (intent != null) {
            if (result is ContainerTradeResult.Success) saleRewards?.completed(intent)
            else saleRewards?.aborted(intent)
        }
        if (result is ContainerTradeResult.Success) {
            val currencyVerified = net.badgersmc.em.infrastructure.website.salesCurrencyVerified()
            val facts = runCatching {
                net.badgersmc.em.domain.shop.WebsiteSaleFacts(
                    shop.direction, cost, scaledSell, shop.stallId, currencyVerified,
                    shop.adminShop, ctx.stallOwnerId?.let { ctx.player.uniqueId == it || ctx.player.uniqueId == ctx.ownerUuid },
                    sellStack.hasItemMeta() && !ItemStackMatch.matches(sellStack, ItemStack(sellStack.type)),
                    ctx.ownerType == OwnerType.GUILD,
                    ctx.guildId?.let { id -> guildProvider?.verifiedMembership(ctx.player.uniqueId, id.toString()) },
                )
            }.getOrNull()
            val eligible = facts?.let(net.badgersmc.em.domain.shop.WebsiteSaleEligibility::accepts) == true
            val awardOwner = if (eligible) runCatching { saleAwardOwner(ctx) }.getOrNull() else null
            val possiblyEligible = facts?.let {
                net.badgersmc.em.domain.shop.WebsiteSaleEligibility.accepts(it.copy(
                    ownShop = it.ownShop ?: false, guildMemberBuyer = it.guildMemberBuyer ?: false,
                ))
            } ?: (currencyVerified && cost > 0 && !shop.adminShop)
            publishShopTransaction(TransactionEventData(ctx.player, ctx.ownerUuid, sellStack, scaledSell, cost,
                shop.id, shop.direction, ctx.guildId, shop.stallId, eligible && (ctx.guildId == null || awardOwner != null),
                awardOwner, possiblyEligible && awardOwner == null))
        }
        return result
    }

    @Suppress("ReturnCount")
    private fun executePaidSell(playerUuid: UUID, ctx: TradeContext, order: SaleOrder): ContainerTradeResult {
        val (collectedItems, removalResult) = removeAndCollectSimilar(ctx.containerInv, order.stack, order.amount, ItemStackMatch.stockMatcher(order.stack))
        if (removalResult.isNotEmpty()) {
            val restored = InventoryTradeDelivery.restoreItems(ctx.containerInv, collectedItems)
            return inventoryFailure(ctx.player, "Stock mismatch - container changed", restored)
        }
        val paymentFailure = collectSalePayment(playerUuid, ctx, order.cost, collectedItems)
        if (paymentFailure != null) return paymentFailure
        return deliverSale(playerUuid, ctx, order, collectedItems)
    }

    private fun collectSalePayment(
        playerUuid: UUID, ctx: TradeContext, cost: Long, collectedItems: List<ItemStack>,
    ): ContainerTradeResult? {
        if (cost <= 0L) return null
        if (!economy.withdraw(playerUuid, cost)) {
            val restored = InventoryTradeDelivery.restoreItems(ctx.containerInv, collectedItems)
            return inventoryFailure(ctx.player, "Withdraw failed", restored)
        }

        val guildId = ctx.guildId
        if (!depositToShop(guildId, ctx.ownerUuid, cost, ctx.player.name)) {
            val restored = InventoryTradeDelivery.restoreItems(ctx.containerInv, collectedItems)
            val playerRefunded = economy.deposit(playerUuid, cost)
            if (!restored) alertItemRollback(ctx.player, "Stock restore after payment failure")
            return ContainerTradeResult.CompensationFailed(
                error = guildPaymentFailure(guildId, "Owner deposit failed").reason,
                compensation = when {
                    !restored -> "Stock return incomplete - contact staff"
                    playerRefunded -> "Player refunded"
                    else -> "Partial compensation - player refund failed"
                }
            )
        }

        return null
    }

    private fun deliverSale(
        playerUuid: UUID, ctx: TradeContext, order: SaleOrder, collectedItems: List<ItemStack>,
    ): ContainerTradeResult {
        val delivery = InventoryTradeDelivery.deliver(ctx.player.inventory, collectedItems)
        if (delivery.leftoverAmount > 0) {
            val itemsRestored = InventoryTradeDelivery.rollback(ctx.player.inventory, ctx.containerInv, delivery)
            if (!itemsRestored) alertItemRollback(ctx.player, "Stock restore after incomplete delivery")
            val fundsRestored = reverseSalePayment(ctx.guildId, ctx.ownerUuid, playerUuid, ctx.player.name, order.cost)
            val rolledBack = itemsRestored && fundsRestored
            return ContainerTradeResult.CompensationFailed(
                error = "Inventory full",
                compensation = if (rolledBack) "Trade reversed — check your inventory" else "Trade rollback incomplete — contact staff"
            )
        }

        return ContainerTradeResult.Success("Bought ${order.amount}x for ${order.cost}")
    }

    private data class SaleOrder(val stack: ItemStack, val amount: Int, val cost: Long)

    private fun rollbackBuyItems(ctx: TradeContext, delivery: InventoryTradeDelivery.Result): Boolean {
        val restored = InventoryTradeDelivery.rollback(ctx.containerInv, ctx.player.inventory, delivery)
        if (!restored) alertItemRollback(ctx.player, "Stock restore after shop payment failure")
        return restored
    }

    private fun reverseSalePayment(
        guildId: UUID?, ownerUuid: UUID, playerUuid: UUID, playerName: String, cost: Long,
    ): Boolean {
        if (cost <= 0L) return true
        val fundsReversed = if (guildId != null) {
            guildProvider?.shopBankWithdraw(guildId.toString(), cost, playerName, true) == true
        } else {
            economy.withdraw(ownerUuid, cost)
        }
        val playerRefunded = economy.deposit(playerUuid, cost)
        return fundsReversed && playerRefunded
    }

    private fun alertItemRollback(player: Player, detail: String) {
        compensationAlerts.alert("container-inventory", detail, player.uniqueId, 0L)
    }

    private fun inventoryFailure(player: Player, reason: String, restored: Boolean): ContainerTradeResult {
        if (restored) return ContainerTradeResult.Failure(reason)
        alertItemRollback(player, reason)
        return ContainerTradeResult.CompensationFailed(reason, "Item return incomplete - contact staff")
    }

    private fun incompleteDelivery(player: Player, restored: Boolean): ContainerTradeResult.CompensationFailed {
        if (!restored) alertItemRollback(player, "Incomplete barter delivery")
        return ContainerTradeResult.CompensationFailed("Inventory full",
            if (restored) "Trade reversed" else "Item return incomplete - contact staff")
    }

    private fun canAffordShopCost(guildId: UUID?, ownerUuid: UUID, cost: Long): Boolean {
        return if (guildId != null) {
            guildProvider != null && guildProvider.bankBalance(guildId.toString()) >= cost
        } else {
            economy.balance(ownerUuid) >= cost
        }
    }

    private fun withdrawFromShop(guildId: UUID?, ownerUuid: UUID, cost: Long, playerName: String): Boolean {
        return if (guildId != null) guildProvider?.shopBankWithdraw(guildId.toString(), cost, playerName) ?: false
        else economy.withdraw(ownerUuid, cost)
    }

    private fun depositToShop(guildId: UUID?, ownerUuid: UUID, cost: Long, playerName: String): Boolean {
        return if (guildId != null) guildProvider?.shopBankDeposit(guildId.toString(), cost, playerName) ?: false
        else economy.deposit(ownerUuid, cost)
    }

    private fun refundShop(guildId: UUID?, ownerUuid: UUID, cost: Long, playerName: String): Boolean {
        return if (guildId != null) guildProvider?.shopBankDeposit(guildId.toString(), cost, playerName, true) ?: false
        else economy.deposit(ownerUuid, cost)
    }

    private fun buildSellStack(shop: Shop): ItemStack? {
        val base = deserializeStack(shop.sellItem) ?: return null
        base.amount = shop.sellAmount
        return base
    }

    /** Resolves the guild UUID when the stall is guild-owned, null otherwise. */
    private fun resolveGuildUuid(stall: net.badgersmc.em.domain.stall.Stall): UUID? {
        return if (stall.owner.type == OwnerType.GUILD) {
            runCatching { UUID.fromString(stall.owner.id) }.getOrNull()
        } else null
    }

    private fun saleAwardOwner(ctx: TradeContext): net.badgersmc.em.domain.shop.SaleAwardOwner? {
        val owner = ctx.stallOwnerId ?: return null
        return when (ctx.ownerType) {
            OwnerType.SOLO -> weeklyPlayerNames.nameOf(owner)?.let {
                net.badgersmc.em.domain.shop.SaleAwardOwner(owner, it, owner)
            }
            OwnerType.GUILD -> guildAwardOwner(owner)
            OwnerType.NONE -> null
        }
    }

    private fun guildAwardOwner(owner: UUID): net.badgersmc.em.domain.shop.SaleAwardOwner? {
        val guild = guildProvider?.guildById(owner.toString()) ?: return null
        val leader = guildProvider.visualById(guild.id)?.leaderId ?: return null
        return net.badgersmc.em.domain.shop.SaleAwardOwner(owner, guild.name, leader)
    }

    private fun ownerUuid(stall: net.badgersmc.em.domain.stall.Stall): UUID? =
        runCatching { UUID.fromString(stall.owner.id) }.getOrNull()

    // --- Barter trade (TRADE direction) ---

    private data class BarterPreconditions(
        val ctx: TradeContext? = null,
        val sellStack: ItemStack? = null,
        val costStack: ItemStack? = null,
        val result: ContainerTradeResult.Failure? = null
    )

    private fun barterPreconditions(shop: Shop, playerUuid: UUID): BarterPreconditions {
        val stall = resolveStall(shop)
            ?: return BarterPreconditions(result = ContainerTradeResult.Failure("Stall not found"))
        if (stall.state == StallState.GRACE)
            return BarterPreconditions(result = ContainerTradeResult.Failure("Stall rent is overdue — owner must pay before trades resume"))
        if (shopVault == null) return BarterPreconditions(result = ContainerTradeResult.Failure("Vault unavailable"))
        val (player, stacks) = resolveBarterPlayer(playerUuid, shop)
            ?: return BarterPreconditions(result = ContainerTradeResult.Failure("Invalid item"))
        val container = validateBarterStock(shop, player, stacks.first, stacks.second)
            ?: return BarterPreconditions(result = ContainerTradeResult.Failure("Out of stock"))
        return BarterPreconditions(
            TradeContext(shop.owner, resolveGuildUuid(stall), player, container.inventory, stall.owner.type, ownerUuid(stall), stall.tradePolicyScope()),
            stacks.first, stacks.second
        )
    }

    /** Gets online player + deserialized barter stacks, or null. Sets costStack.amount. */
    private fun resolveBarterPlayer(playerUuid: UUID, shop: Shop): Pair<Player, Pair<ItemStack, ItemStack>>? {
        val player = getPlayer(playerUuid) ?: return null
        val stacks = buildBarterStacks(shop) ?: return null
        stacks.second.amount = shop.costAmount
        return Pair(player, stacks)
    }

    /** Validates player has cost items and container has sell stock. Returns container or null. */
    private fun validateBarterStock(shop: Shop, player: Player, sellStack: ItemStack, costStack: ItemStack): Container? {
        if (!inventoryHasAtLeast(player.inventory, costStack, shop.costAmount)) return null
        val container = getContainer(shop) ?: return null
        if (!inventoryHasStock(container.inventory, sellStack, shop.sellAmount)) return null
        return container
    }

    /** Returns the stall or null. Payment owner is always [Shop.owner], not the stall owner. */
    private fun resolveStall(shop: Shop): net.badgersmc.em.domain.stall.Stall? =
        stallRepository.findById(StallId(shop.stallId))

    /** Returns online player + deserialized sell stack, or null if either fails. */
    private fun resolvePlayerAndSellStack(shop: Shop, playerUuid: UUID): Pair<Player, ItemStack>? {
        val player = getPlayer(playerUuid) ?: return null
        val sellStack = buildSellStack(shop) ?: return null
        return Pair(player, sellStack)
    }

    /** Deserializes both sell and cost stacks, or null if either fails. */
    private fun buildBarterStacks(shop: Shop): Pair<ItemStack, ItemStack>? {
        val sellStack = buildSellStack(shop) ?: return null
        val costStack = deserializeStack(shop.costItem) ?: return null
        return Pair(sellStack, costStack)
    }

    private fun executeBarterTransaction(
        shop: Shop, ctx: TradeContext, sellStack: ItemStack, costStack: ItemStack
    ): ContainerTradeResult {
        // Remove cost items from player, check for partial failure
        val (paidItems, costLeftover) = removeAndCollectSimilar(ctx.player.inventory, costStack, costStack.amount)
        if (costLeftover.isNotEmpty()) {
            val restored = InventoryTradeDelivery.restoreItems(ctx.player.inventory, paidItems)
            return inventoryFailure(ctx.player, "Cannot afford cost - missing items", restored)
        }
        // Remove sell items from container, check for partial failure
        val (collectedItems, sellLeftover) = removeAndCollectSimilar(ctx.containerInv, sellStack, sellStack.amount, ItemStackMatch.stockMatcher(sellStack))
        if (sellLeftover.isNotEmpty()) {
            val paymentRestored = InventoryTradeDelivery.restoreItems(ctx.player.inventory, paidItems)
            val itemRestored = InventoryTradeDelivery.restoreItems(ctx.containerInv, collectedItems)
            return inventoryFailure(ctx.player, "Out of stock - container has fewer items than listed", paymentRestored && itemRestored)
        }
        // Give actual container items to player (REQ-301), not deserialized template
        val delivery = InventoryTradeDelivery.deliver(ctx.player.inventory, collectedItems)
        if (delivery.leftoverAmount > 0) {
            val productRestored = InventoryTradeDelivery.rollback(ctx.player.inventory, ctx.containerInv, delivery)
            val paymentRestored = InventoryTradeDelivery.restoreItems(ctx.player.inventory, paidItems)
            return incompleteDelivery(ctx.player, productRestored && paymentRestored)
        }
        // Give cost items to owner's vault (REQ — V016 shop vault contract)
        try {
            shopVault!!.deposit(ctx.ownerUuid, costStack, costStack.amount)
        } catch (e: Exception) {
            return rollbackBarterAfterVaultFailure(ctx, delivery, paidItems, costStack.amount, e)
        }
        publishShopTransaction(TransactionEventData(ctx.player, ctx.ownerUuid, sellStack, shop.sellAmount, 0, shop.id, shop.direction, ctx.guildId, shop.stallId))
        return ContainerTradeResult.Success("Traded ${shop.sellAmount}x for ${shop.costAmount}x")
    }

    private fun rollbackBarterAfterVaultFailure(
        ctx: TradeContext,
        delivery: InventoryTradeDelivery.Result,
        paidItems: List<ItemStack>,
        cost: Int,
        cause: Exception,
    ): ContainerTradeResult {
        val productReturned = InventoryTradeDelivery.rollback(ctx.player.inventory, ctx.containerInv, delivery)
        val paymentRestored = InventoryTradeDelivery.restoreItems(ctx.player.inventory, paidItems)
        log.log(java.util.logging.Level.WARNING, "Barter vault deposit failed after inventory mutation", cause)
        if (productReturned && paymentRestored) {
            return ContainerTradeResult.Failure("Barter vault unavailable; trade was rolled back")
        }
        val detail = "vault deposit threw '${cause.message}'; productReturned=$productReturned, paymentRestored=$paymentRestored"
        compensationAlerts.alert("barter-vault-deposit", detail, ctx.player.uniqueId, cost.toLong())
        return ContainerTradeResult.CompensationFailed("Barter vault persistence failed", detail)
    }

    /**
     * Executes a barter trade using a cost item already placed into a GUI slot.
     * The cost item has already been removed from the player's inventory — it sits
     * in the GUI inventory, and the caller manages the slot lifecycle.  This method
     * only consumes the cost conceptually and deposits it to the owner's vault.
     *
     * @param shop      the barter (TRADE-direction) shop
     * @param playerUuid the clicking player's UUID
     * @param placedCost the cost ItemStack sitting in the GUI placement slot (not cloned)
     * @param multiplier the number of trade-units to execute at once
     */
    fun executeTradeWithItem(
        shop: Shop, playerUuid: UUID, placedCost: ItemStack, multiplier: Int
    ): ContainerTradeResult {
        if (shop.frozen) return logFail(playerUuid, shop.id, "trade_item", "frozen")
        if (!shop.adminShop && !stallAccess.allows(shop.stallId, playerUuid, net.badgersmc.em.domain.stall.StallCapability.TRADE)) return logFail(playerUuid, shop.id, "trade", "Stall trading access denied")
        if (shop.sellAmount <= 0 || shop.costAmount <= 0) return logFail(playerUuid, shop.id, "trade_item", "invalid amounts")
        if (shopVault == null) return logFail(playerUuid, shop.id, "trade_item", "vault unavailable")
        val pre = slotTradePreconditions(shop, playerUuid)
        if (pre.result != null) return logFail(playerUuid, shop.id, "trade_item", pre.result!!.reason)
        val amounts = SlotTradeAmounts(shop.sellAmount * multiplier, shop.costAmount * multiplier)
        val validFail = validateSlotTrade(shop, pre.ctx!!, placedCost, amounts, playerUuid)
        if (validFail != null) return logFail(playerUuid, shop.id, "trade_item", validFail.reason)
        return executeSlotTradeTransfer(pre.ctx, shop, placedCost, amounts)
            .logFail(playerUuid, shop.id, "trade_item")
    }

    private fun validateSlotTrade(
        shop: Shop, ctx: SlotTradeContext, placedCost: ItemStack, amounts: SlotTradeAmounts, playerUuid: UUID
    ): ContainerTradeResult.Failure? {
        val expectedCost = deserializeStack(shop.costItem)
            ?: return ContainerTradeResult.Failure("Invalid item")
        if (!placedCost.isSimilar(expectedCost))
            return ContainerTradeResult.Failure("Wrong trade item")
        if (placedCost.amount < amounts.cost)
            return ContainerTradeResult.Failure("Cannot afford cost — need ${amounts.cost}, have ${placedCost.amount}")
        if (!inventoryHasStock(ctx.container.inventory, ctx.sellStack, amounts.sell))
            return ContainerTradeResult.Failure("Out of stock")
        if (!inventoryCanFit(ctx.player.inventory, ctx.sellStack, amounts.sell))
            return ContainerTradeResult.Failure("Inventory full")
        return checkGuildPolicy(shop, ctx.stall, playerUuid)
    }

    private data class SlotTradeAmounts(val sell: Int, val cost: Int)

    private data class SlotTradeContext(
        val player: Player,
        val container: Container,
        val sellStack: ItemStack,
        val ownerUuid: UUID,
        val stall: net.badgersmc.em.domain.stall.Stall,
    )

    private data class SlotTradePreconditions(
        val ctx: SlotTradeContext? = null,
        val result: ContainerTradeResult.Failure? = null,
    )

    private fun slotTradePreconditions(shop: Shop, playerUuid: UUID): SlotTradePreconditions {
        val stall = resolveStall(shop)
            ?: return SlotTradePreconditions(result = ContainerTradeResult.Failure("Stall not found"))
        if (stall.state == StallState.GRACE)
            return SlotTradePreconditions(result = ContainerTradeResult.Failure("Stall rent is overdue — owner must pay before trades resume"))
        val player = getPlayer(playerUuid)
            ?: return SlotTradePreconditions(result = ContainerTradeResult.Failure("Player offline"))
        val (container, sellStack) = resolveContainerStock(shop)
            ?: return SlotTradePreconditions(result = ContainerTradeResult.Failure("Container unavailable"))
        return SlotTradePreconditions(ctx = SlotTradeContext(player, container, sellStack, shop.owner, stall))
    }

    private fun resolveContainerStock(shop: Shop): Pair<Container, ItemStack>? {
        val container = getContainer(shop) ?: return null
        val sellStack = buildSellStack(shop) ?: return null
        return Pair(container, sellStack)
    }

    private fun checkGuildPolicy(
        shop: Shop, stall: net.badgersmc.em.domain.stall.Stall, playerUuid: UUID
    ): ContainerTradeResult.Failure? {
        val (_, policyFailure) = resolveEffectiveCost(shop, playerUuid, 0L, stall.tradePolicyScope())
        return policyFailure
    }

    @Suppress("ReturnCount", "CyclomaticComplexMethod")
    private fun executeSlotTradeTransfer(ctx: SlotTradeContext, shop: Shop, placedCost: ItemStack, amounts: SlotTradeAmounts): ContainerTradeResult {
        val (collectedItems, sellLeftover) = removeAndCollectSimilar(ctx.container.inventory, ctx.sellStack, amounts.sell, ItemStackMatch.stockMatcher(ctx.sellStack))
        if (sellLeftover.isNotEmpty()) {
            val restored = InventoryTradeDelivery.restoreItems(ctx.container.inventory, collectedItems)
            return inventoryFailure(ctx.player, "Stock mismatch - container changed", restored)
        }
        // Deliver actual container items (REQ-301), not deserialized template
        val delivery = InventoryTradeDelivery.deliver(ctx.player.inventory, collectedItems)
        if (delivery.leftoverAmount > 0) {
            val restored = InventoryTradeDelivery.rollback(ctx.player.inventory, ctx.container.inventory, delivery)
            return incompleteDelivery(ctx.player, restored)
        }
        try {
            shopVault!!.deposit(ctx.ownerUuid, placedCost.clone().apply { amount = amounts.cost }, amounts.cost)
        } catch (e: Exception) {
            val productReturned = InventoryTradeDelivery.rollback(ctx.player.inventory, ctx.container.inventory, delivery)
            log.log(java.util.logging.Level.WARNING, "Placement barter vault deposit failed after inventory mutation", e)
            if (productReturned) {
                return ContainerTradeResult.Failure("Barter vault unavailable; trade was rolled back")
            }
            val detail = "vault deposit threw '${e.message}'; productReturned=$productReturned; payment remains in placement slot"
            compensationAlerts.alert("placement-barter-vault-deposit", detail, ctx.player.uniqueId, amounts.cost.toLong())
            return ContainerTradeResult.CompensationFailed("Barter vault persistence failed", detail)
        }
        publishShopTransaction(TransactionEventData(ctx.player, ctx.ownerUuid, ctx.sellStack, amounts.sell, 0, shop.id, shop.direction, stallId = shop.stallId))
        return ContainerTradeResult.Success("Traded ${amounts.sell}x for ${amounts.cost}x")
    }

    protected open fun getContainer(shop: Shop): Container? {
        val world = Bukkit.getWorld(shop.containerWorld) ?: return null
        return world.getBlockAt(shop.containerX, shop.containerY, shop.containerZ).state as? Container
    }

    protected open fun getPlayer(uuid: UUID): Player? = Bukkit.getPlayer(uuid)

    protected open fun deserializeStack(base64: String): ItemStack? = ItemStackSerializer.deserialize(base64)

    private fun inventoryHasStock(inventory: Inventory, template: ItemStack, amount: Int): Boolean =
        if (ItemStackMatch.hasStockVariants(template)) ItemStackMatch.countStock(inventory, template) >= amount
        else inventoryHasAtLeast(inventory, template, amount)

    protected open fun inventoryHasAtLeast(inventory: Inventory, template: ItemStack, amount: Int): Boolean =
        ItemStackMatch.containsAtLeastSimilar(inventory, template, amount)

    protected open fun inventoryCanFit(inventory: Inventory, template: ItemStack, amount: Int): Boolean =
        ItemStackMatch.canFitSimilar(inventory, template, amount)

    private fun resolveEffectiveCost(
        shop: Shop,
        playerUuid: UUID,
        baseCost: Long,
        scope: String?,
    ): Pair<Long, ContainerTradeResult.Failure?> {
        val policy = tradePolicy ?: return baseCost to null
        if (scope == null) return baseCost to null
        return when (val stance = policy.stanceFor(scope, playerUuid, shop.direction)) {
            is GuildTradePolicyService.TradeStance.Embargoed ->
                0L to ContainerTradeResult.Failure("Your guild is embargoed from trading here")
            is GuildTradePolicyService.TradeStance.Allowed -> {
                val adjusted = (baseCost * stance.factor).roundToLong().coerceAtLeast(0L)
                adjusted to null
            }
        }
    }

    private fun guildPaymentFailure(guildId: UUID?, defaultMessage: String): ContainerTradeResult.Failure {
        if (guildId != null && guildProvider == null) {
            return ContainerTradeResult.Failure("Guild bank is unavailable")
        }
        return ContainerTradeResult.Failure(defaultMessage)
    }

    private fun logFail(playerUuid: UUID, shopId: Long, dir: String, reason: String): ContainerTradeResult.Failure {
        log.info("TRADE_FAIL shop=$shopId dir=$dir buyer=$playerUuid reason=$reason")
        return ContainerTradeResult.Failure(reason)
    }

    /** Wraps execution-phase failures (Failure / CompensationFailed) so the
     *  new TRADE log covers mid-transaction failures, not just preconditions. */
    private fun ContainerTradeResult.logFail(playerUuid: UUID, shopId: Long, dir: String): ContainerTradeResult {
        when (this) {
            is ContainerTradeResult.Failure -> log.info("TRADE_FAIL shop=$shopId dir=$dir buyer=$playerUuid reason=$reason")
            is ContainerTradeResult.CompensationFailed -> log.info("TRADE_FAIL shop=$shopId dir=$dir buyer=$playerUuid reason=$error compensation=$compensation")
            else -> { /* success — already logged in fireTransactionEvent */ }
        }
        return this
    }
}
