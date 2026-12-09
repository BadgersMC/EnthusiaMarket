package net.badgersmc.em.infrastructure.commands

import net.badgersmc.em.interaction.MarketText
import net.kyori.adventure.text.Component
import net.badgersmc.em.application.StallAccessIndex
import net.badgersmc.em.application.StallAccessSettingsService
import net.badgersmc.em.domain.ports.GuildProvider
import net.badgersmc.em.infrastructure.bedrock.PlayerNameResolver
import net.badgersmc.em.infrastructure.listeners.StallAccessProjection
import net.badgersmc.em.infrastructure.listeners.StallContainerInspection
import net.badgersmc.em.interaction.gui.StallAccessMenu
import net.badgersmc.em.interaction.StallAccessUi
import net.badgersmc.nexus.commands.annotations.Arg
import net.badgersmc.nexus.commands.annotations.Command
import net.badgersmc.nexus.commands.annotations.Context
import net.badgersmc.nexus.paper.commands.annotations.Suggests
import net.badgersmc.nexus.paper.commands.annotations.Permission
import net.badgersmc.nexus.paper.commands.annotations.Subcommand
import org.bukkit.entity.Player

@Command(name = "stallaccess", description = "Configure your stall access")
class StallAccessCommands(
    private val index: StallAccessIndex,
    private val service: StallAccessSettingsService,
    private val guilds: GuildProvider,
    private val names: PlayerNameResolver,
    private val projection: StallAccessProjection,
    private val inspection: StallContainerInspection,
) {
    @Subcommand("inspectmode")
    fun inspectMode(@Context player: Player) = inspection.toggle(player)

    @Subcommand("containers")
    fun containers(@Context player: Player, @Arg("stall") @Suggests("inspectableStalls") id: String) =
        inspection.listContainers(player, id)

    @Subcommand("containers page")
    fun containersPage(@Context player: Player, @Arg("stall") @Suggests("inspectableStalls") id: String, @Arg("page") page: Int) =
        inspection.listContainers(player, id, page)

    @Subcommand("inspect")
    fun inspect(
        @Context player: Player,
        @Arg("stall") @Suggests("inspectableStalls") id: String,
        @Arg("x") x: Int,
        @Arg("y") y: Int,
        @Arg("z") z: Int,
    ) = inspection.inspect(player, id, x, y, z)

    @Subcommand("settings")
    @Permission("enthusiamarket.shop.use")
    fun settings(@Context player: Player, @Arg("stall") @Suggests("managedStalls") id: String) {
        runCatching { service.refreshIfUncertain(id) }
        StallAccessMenu(index, service, guilds, projection).open(player, id)
    }

    @Subcommand("blacklist")
    @Permission("enthusiamarket.shop.use")
    fun blacklist(@Context actor: Player, @Arg("stall") @Suggests("managedStalls") id: String, @Arg("player") @Suggests("visiblePlayers") name: String, @Arg("blocked") @Suggests("booleans") blocked: String) {
        val stall = index.cached(id) ?: return
        if (!service.mayManage(stall, actor.uniqueId)) { actor.sendMessage(Component.text("You cannot manage this stall.", MarketText.error)); return }
        val value = blocked.toBooleanStrictOrNull() ?: run { actor.sendMessage(Component.text("Use true or false.", MarketText.cream)); return }
        val target = names.resolve(name) ?: run { actor.sendMessage(Component.text("Player not found.", MarketText.error)); return }
        persistBlacklist(actor, id, target.uniqueId, value)
    }

    private fun persistBlacklist(actor: Player, id: String, target: java.util.UUID, value: Boolean) {
        runCatching { service.edit(actor.uniqueId, id) {
            it.copy(blacklist = if (value) it.blacklist + target else it.blacklist - target)
        } }.onSuccess { actor.sendMessage(Component.text("Stall blacklist updated.", MarketText.sage)) }
            .onFailure { actor.sendMessage(Component.text(StallAccessUi.failure("blacklist stall=$id actor=${actor.uniqueId}", it), MarketText.error)) }
    }
}
