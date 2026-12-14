package net.badgersmc.em.application

import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack

internal fun transferSimilar(
    source: Inventory,
    dest: Inventory,
    template: ItemStack,
    amount: Int,
): TransferResult {
    if (!source.storageContents.isNullOrEmpty()) {
        if (!ItemStackMatch.containsAtLeastSimilar(source, template, amount)) return TransferResult.SourceFailure()
        if (!ItemStackMatch.canFitSimilar(dest, template, amount)) return TransferResult.DestFull()
    }
    val (collected, missing) = removeAndCollectSimilar(source, template, amount)
    if (missing.isNotEmpty()) {
        return TransferResult.SourceFailure(InventoryTradeDelivery.restoreItems(source, collected))
    }
    val delivery = InventoryTradeDelivery.deliver(dest, collected)
    if (delivery.leftoverAmount > 0) {
        return TransferResult.DestFull(InventoryTradeDelivery.rollback(dest, source, delivery))
    }
    return TransferResult.Success(delivery)
}

/**
 * Collect only storage items actually removed, retaining exact metadata.
 * Only disposable arguments go to removeItem: the API can resize its argument.
 * Returns (collected: List<ItemStack>, leftovers: Map<Int, ItemStack>).
 */
internal fun removeAndCollectSimilar(
    source: Inventory,
    template: ItemStack,
    amount: Int,
    matches: (ItemStack) -> Boolean = { ItemStackMatch.isSimilarIgnoringDamageNullZero(it, template) },
): Pair<List<ItemStack>, Map<Int, ItemStack>> {
    val collected = mutableListOf<ItemStack>()
    val contents = source.storageContents.orEmpty()
    var remaining = amount
    // An adapter without a storage view can still perform an exact template removal.
    val candidates = if (contents.isEmpty()) listOf(template to amount)
        else contents.filterNotNull().filter(matches).map { it.clone() to it.amount }
    for ((item, available) in candidates) {
        if (remaining <= 0) break
        val take = minOf(available, remaining)
        if (take <= 0) continue
        val leftover = source.removeItem(item.clone().apply { this.amount = take }).values.sumOf { it.amount }
        val taken = take - leftover.coerceIn(0, take)
        if (taken > 0) collected.add(item.clone().apply { this.amount = taken })
        remaining -= taken
        if (leftover > 0) break
    }
    return collected to if (remaining <= 0) emptyMap() else mapOf(0 to template.clone().apply { this.amount = remaining })
}
