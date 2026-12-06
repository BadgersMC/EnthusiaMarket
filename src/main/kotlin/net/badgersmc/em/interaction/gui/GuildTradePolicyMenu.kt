package net.badgersmc.em.interaction.gui

import com.github.stefvanschie.inventoryframework.adventuresupport.ComponentHolder
import com.github.stefvanschie.inventoryframework.gui.GuiItem
import com.github.stefvanschie.inventoryframework.gui.type.ChestGui
import net.badgersmc.em.interaction.blockItemTheft
import com.github.stefvanschie.inventoryframework.pane.OutlinePane
import com.github.stefvanschie.inventoryframework.pane.Pane
import com.github.stefvanschie.inventoryframework.pane.StaticPane
import com.github.stefvanschie.inventoryframework.pane.util.Slot
import net.badgersmc.em.application.GuildTradePolicyService
import net.badgersmc.em.domain.guild.GuildTradePolicy
import net.badgersmc.em.domain.guild.PolicyKind
import net.badgersmc.em.domain.guild.PERSONAL_POLICY_PREFIX
import net.badgersmc.em.domain.ports.GuildProvider
import net.badgersmc.nexus.i18n.LangService
import net.badgersmc.em.interaction.Menu
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import java.util.UUID

/**
 * MANAGE_SHOPS GUI listing a guild's tariff/embargo policies. Click a policy to
 * adjust it; the "+" button opens the guild picker. All mutations route through
 * [GuildTradePolicyService] (which re-validates + broadcasts).
 */
class GuildTradePolicyMenu(
    private val actor: UUID,
    private val ownerGuildId: String,
    private val policyService: GuildTradePolicyService,
    private val guildProvider: GuildProvider,
    private val lang: LangService,
) : Menu {

    private val personal = ownerGuildId.startsWith(PERSONAL_POLICY_PREFIX)

    override fun open(player: Player) = render(player)

    private fun render(player: Player, requestedPage: Int = 0) {
        val policies = policyService.list(ownerGuildId)
        val page = requestedPage.coerceIn(0, ((policies.size - 1) / PER_PAGE).coerceAtLeast(0))
        val visible = policies.drop(page * PER_PAGE).take(PER_PAGE)
        val rows = guildPolicyContentRows(visible.size)
        val gui = ChestGui(rows + 1, ComponentHolder.of(lang.msg(if (personal) "gui.guildpolicy.personal_title" else "gui.guildpolicy.title")))
        val pane = OutlinePane(9, rows, Pane.Priority.LOWEST)
        visible.forEach { policy ->
            pane.addItem(GuiItem(icon(policy)) { ev ->
                ev.isCancelled = true
                // Only left/right clicks mutate; ignore middle/drop/number-key clicks.
                if (ev.isLeftClick || ev.isRightClick) mutate(player, policy, ev.isLeftClick, ev.isShiftClick)
            })
        }
        gui.addPane(Slot.fromXY(0, 0), pane)
        gui.addPane(Slot.fromXY(0, rows), controls(player, page, (page + 1) * PER_PAGE < policies.size))
        gui.blockItemTheft()
        gui.show(player)
    }

    private fun controls(player: Player, page: Int, hasNext: Boolean): StaticPane {
        val bar = StaticPane(9, 1)
        bar.addItem(guildPolicyGuide(lang, personal), 1, 0)
        if (page > 0) bar.addItem(GuiItem(named(Material.ARROW, lang.msg("gui.common.prev"))) {
            it.isCancelled = true
            render(player, page - 1)
        }, 0, 0)
        bar.addItem(GuiItem(named(Material.RAW_GOLD, lang.msg("gui.guildpolicy.add"), lang.msg("gui.guildpolicy.pick_hint"))) {
            it.isCancelled = true
            GuildPickerMenu(actor, ownerGuildId, policyService, guildProvider, lang).open(player)
        }, 4, 0)
        if (hasNext) bar.addItem(GuiItem(named(Material.ARROW, lang.msg("gui.common.next"))) {
            it.isCancelled = true
            render(player, page + 1)
        }, 8, 0)
        return bar
    }

    private fun mutate(player: Player, policy: GuildTradePolicy, left: Boolean, shift: Boolean) {
        when (val result = applyClick(policy, left, shift)) {
            is GuildTradePolicyService.PolicyResult.Invalid ->
                player.sendMessage(lang.msg("gui.guildpolicy.invalid", "reason" to result.reason))
            GuildTradePolicyService.PolicyResult.Denied ->
                player.sendMessage(lang.msg(if (personal) "gui.guildpolicy.personal_denied" else "gui.guildpolicy.denied"))
            GuildTradePolicyService.PolicyResult.Ok -> Unit
        }
        render(player)
    }

    internal fun applyClick(policy: GuildTradePolicy, left: Boolean, shift: Boolean): GuildTradePolicyService.PolicyResult =
        when {
            shift -> if (left) policyService.setEmbargo(actor, ownerGuildId, policy.targetGuildId)
                     else policyService.clear(actor, ownerGuildId, policy.targetGuildId)
            left -> policyService.setTariff(actor, ownerGuildId, policy.targetGuildId, stepUp(currentRate(policy)))
            // Right-click at min tariff removes policy instead of silently no-oping
            else -> {
                val current = currentRate(policy)
                if (current <= MIN_TARIFF_PCT) policyService.clear(actor, ownerGuildId, policy.targetGuildId)
                else policyService.setTariff(actor, ownerGuildId, policy.targetGuildId, stepDown(current))
            }
        }

    private fun currentRate(policy: GuildTradePolicy): Int =
        if (policy.kind == PolicyKind.TARIFF) policy.ratePct else MIN_TARIFF_PCT

    private fun icon(policy: GuildTradePolicy): ItemStack {
        val target = guildProvider.guildById(policy.targetGuildId)?.name ?: policy.targetGuildId
        val line = if (policy.kind == PolicyKind.EMBARGO) {
            lang.msg("gui.guildpolicy.icon_embargo", "target" to target)
        } else {
            lang.msg("gui.guildpolicy.icon_tariff", "target" to target, "rate" to policy.ratePct)
        }
        return guildPolicyBanner(
            guildProvider.visualById(policy.targetGuildId)?.banner, line,
            lang.msg("gui.guildpolicy.adjust"), lang.msg("gui.guildpolicy.block_clear"),
        )
    }

    private fun named(material: Material, name: Component, vararg lore: Component): ItemStack =
        ItemStack(material).apply {
            itemMeta = itemMeta?.also { m -> m.displayName(name); if (lore.isNotEmpty()) m.lore(lore.toList()) }
        }

    companion object {
        const val MIN_TARIFF_PCT = 5
        private const val PER_PAGE = 45
        fun stepUp(current: Int): Int = (current + 5).coerceAtMost(GuildTradePolicyService.MAX_TARIFF_PCT)
        fun stepDown(current: Int): Int = (current - 5).coerceAtLeast(MIN_TARIFF_PCT)
    }
}
