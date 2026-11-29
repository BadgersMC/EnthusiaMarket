package net.badgersmc.em.application

import net.badgersmc.em.domain.sign.PurchaseSign
import net.badgersmc.em.domain.stall.StallId
import net.badgersmc.nexus.annotations.Service
import org.bukkit.plugin.java.JavaPlugin
import java.nio.charset.StandardCharsets
import java.nio.file.Files

/** Reads and validates a complete purchase-price sheet before applying it. */
@Service
class PurchaseSignPriceImporter(
    private val prices: PurchaseSignPriceService,
    private val plugin: JavaPlugin,
) {
    fun importFile(fileName: String): List<PurchaseSign> {
        val safeName = fileName.trim()
        require(safeName.matches(Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,63}\\.csv", RegexOption.IGNORE_CASE))) {
            "Use a CSV file name from plugins/EnthusiaMarket/purchase-sign-prices/"
        }
        val directory = plugin.dataFolder.toPath().resolve("purchase-sign-prices").normalize()
        val file = directory.resolve(safeName).normalize()
        require(file.startsWith(directory)) { "Invalid price sheet path" }
        Files.createDirectories(directory)
        require(Files.isRegularFile(file)) { "Price sheet not found in plugins/EnthusiaMarket/purchase-sign-prices/" }
        require(Files.size(file) <= MAX_FILE_SIZE) { "CSV exceeds 64 KiB" }
        val rows = Files.readAllLines(file, StandardCharsets.UTF_8)
        return prices.apply(parsePriceMap(rows))
    }

    private fun parsePriceMap(rows: List<String>): Map<StallId, Long> {
        require(rows.firstOrNull()?.trim()?.removePrefix("\uFEFF") == HEADER) {
            "First CSV row must be $HEADER"
        }
        val priceRows = rows.drop(1).filter { it.isNotBlank() }.mapIndexed { index, line ->
            val columns = line.split(',')
            require(columns.size == 2) { "Invalid CSV row ${index + 2}" }
            val stallId = columns[0].trim()
            val price = columns[1].trim().toLongOrNull()
            require(stallId.matches(STALL_ID) && price != null && price > 0) {
                "Invalid stall or positive whole-number price on CSV row ${index + 2}"
            }
            StallId(stallId) to price
        }
        val priceMap = priceRows.toMap()
        require(priceMap.size == priceRows.size) { "Duplicate stall ID in price sheet" }
        return priceMap
    }

    private companion object {
        const val HEADER = "stall_id,price"
        const val MAX_FILE_SIZE = 64 * 1024L
        val STALL_ID = Regex("stall[1-9][0-9]*")
    }
}
