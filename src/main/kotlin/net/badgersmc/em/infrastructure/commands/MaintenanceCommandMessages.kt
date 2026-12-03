package net.badgersmc.em.infrastructure.commands

import net.badgersmc.em.application.MaintenanceFreezeResult
import net.badgersmc.em.application.MaintenanceFreezeService
import net.badgersmc.nexus.i18n.LangService
import org.bukkit.command.CommandSender
import java.time.Duration
import java.time.Instant
import net.badgersmc.em.interaction.MarketTime

/** Formats the player-facing responses for maintenance timer controls. */
internal class MaintenanceCommandMessages(
    private val lang: LangService,
    private val freeze: MaintenanceFreezeService,
) {
    fun freeze(sender: CommandSender) {
        val message = when (val result = freeze.begin()) {
            is MaintenanceFreezeResult.AlreadyActive -> lang.msg(
                "admin.maintenance.freeze.already_active", "since" to MarketTime.dateTime(result.since),
            )
            else -> lang.msg("admin.maintenance.freeze.activated")
        }
        sender.sendMessage(message)
    }

    fun unfreeze(sender: CommandSender) {
        val message = when (val result = freeze.end()) {
            is MaintenanceFreezeResult.Lifted -> lang.msg(
                "admin.maintenance.unfreeze.done", "stalls" to result.stalls,
                "auctions" to result.auctions, "duration" to MarketTime.duration(result.elapsed),
            )
            else -> lang.msg("admin.maintenance.unfreeze.not_frozen")
        }
        sender.sendMessage(message)
    }

    fun status(sender: CommandSender) {
        val status = freeze.status()
        val message = if (status.frozen && status.since != null) {
            lang.msg(
                "admin.maintenance.status.active", "since" to MarketTime.dateTime(status.since),
                "duration" to MarketTime.duration(Duration.between(status.since, Instant.now())),
            )
        } else lang.msg("admin.maintenance.status.inactive")
        sender.sendMessage(message)
    }
}
