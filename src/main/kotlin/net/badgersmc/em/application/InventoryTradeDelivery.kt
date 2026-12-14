package net.badgersmc.em.application

import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack

/** Preserve actual collected stacks and the exact amounts delivered for compensation. */
internal object InventoryTradeDelivery {
    data class Line(val item: ItemStack, val requested: Int, val delivered: Int) {
        val undelivered: Int get() = requested - delivered
    }

    data class Result(val lines: List<Line>) {
        val leftoverAmount: Int get() = lines.sumOf { it.undelivered }
    }

    fun deliver(inventory: Inventory, collectedItems: List<ItemStack>): Result {
        return Result(collectedItems.map { item ->
            val snapshot = item.clone()
            val requested = snapshot.amount
            // Bukkit can mutate the argument even when returning the correct leftovers.
            val leftover = inventory.addItem(snapshot.clone()).values.sumOf { it.amount }
            Line(snapshot, requested, requested - leftover.coerceIn(0, requested))
        })
    }

    /** Each stack is attempted, even if another stack could not be restored. */
    fun restoreItems(inventory: Inventory, items: List<ItemStack>): Boolean {
        var restored = true
        for (item in items) {
            if (inventory.addItem(item.clone()).isNotEmpty()) restored = false
        }
        return restored
    }

    /** Restock undelivered items, plus only the actual quantity reclaimed from the recipient. */
    fun rollback(recipient: Inventory, origin: Inventory, delivery: Result): Boolean {
        var restored = true
        for (line in delivery.lines) {
            if (line.undelivered > 0 && origin.addItem(line.item.withAmount(line.undelivered)).isNotEmpty()) restored = false
            if (line.delivered > 0 && !restoreDelivered(recipient, origin, line)) restored = false
        }
        return restored
    }

    private fun restoreDelivered(recipient: Inventory, origin: Inventory, line: Line): Boolean {
        val notReclaimed = recipient.removeItem(line.item.withAmount(line.delivered)).values.sumOf { it.amount }
        val reclaimed = line.delivered - notReclaimed.coerceIn(0, line.delivered)
        if (reclaimed <= 0) return false
        val overflow = origin.addItem(line.item.withAmount(reclaimed))
        if (overflow.isNotEmpty()) {
            // These items were reclaimed; put the rejected portion back in the old holder
            // rather than granting a second copy or silently overwriting unrelated slots.
            for (item in overflow.values) {
                recipient.addItem(item.clone())
            }
        }
        return notReclaimed == 0 && overflow.isEmpty()
    }

    private fun ItemStack.withAmount(count: Int): ItemStack = clone().apply { amount = count }
}
