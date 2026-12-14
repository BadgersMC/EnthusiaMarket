package net.badgersmc.em.application

/**
 * Transfers the requested items matching the template from
 * source to destination, preserving actual item metadata. A success carries
 * exact delivery evidence for payment rollback. Failures distinguish a fully
 * restored attempt from an incomplete recovery.
 */
internal sealed class TransferResult {
    data class Success(val delivery: InventoryTradeDelivery.Result) : TransferResult()
    data class SourceFailure(val restored: Boolean = true) : TransferResult()
    data class DestFull(val restored: Boolean = true) : TransferResult()
}
