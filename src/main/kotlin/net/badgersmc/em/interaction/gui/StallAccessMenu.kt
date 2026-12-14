package net.badgersmc.em.interaction.gui

import net.badgersmc.em.interaction.MarketText
import com.github.stefvanschie.inventoryframework.adventuresupport.ComponentHolder
import com.github.stefvanschie.inventoryframework.gui.GuiItem
import com.github.stefvanschie.inventoryframework.gui.type.ChestGui
import com.github.stefvanschie.inventoryframework.pane.StaticPane
import com.github.stefvanschie.inventoryframework.pane.util.Slot
import net.badgersmc.em.application.StallAccessIndex
import net.badgersmc.em.application.StallAccessSettingsService
import net.badgersmc.em.domain.ports.GuildProvider
import net.badgersmc.em.domain.stall.OwnerType
import net.badgersmc.em.domain.stall.StallAccessSettings
import net.badgersmc.em.domain.stall.StallCapability
import net.badgersmc.em.infrastructure.listeners.StallAccessProjection
import net.badgersmc.em.infrastructure.lumaguilds.OptionalGuildMenuTitleLookup
import net.badgersmc.em.interaction.blockItemTheft
import net.badgersmc.em.interaction.StallAccessUi
import net.badgersmc.em.interaction.gui.StallAccessLayout.Toggle
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Material
import org.bukkit.enchantments.Enchantment
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemFlag
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.PotionMeta
import org.bukkit.potion.PotionEffectType

/**
 * Stall access settings (REQ-424 layout). Rows 0-4 hold the section, row 5 is a fixed footer of section tabs
 * and page arrows. Every click revalidates current ownership/rank and durable moderation/revision before writing.
 */
class StallAccessMenu(
    private val index: StallAccessIndex,
    private val service: StallAccessSettingsService,
    private val guilds: GuildProvider,
    private val projection: StallAccessProjection,
) {
    private val guildNames = mutableMapOf<String, String>()
    private val labels get() = StallAccessUi.labels

    fun open(player: Player, id: String, section: String = "flags", page: Int = 0) {
        val stall = index.cached(id) ?: return
        if (!service.mayManage(stall, player.uniqueId)) { player.closeInventory(); return }
        val settings = service.current(stall)
        if (section == "allies" || (section.startsWith("ally:") && section.removePrefix("ally:") !in guildNames)) refreshAllyNames(id, settings)
        val plainTitle = labels.title(id, section, guildNames[section.removePrefix("ally:")])
        val title = if (stall.owner.type == OwnerType.GUILD) {
            OptionalGuildMenuTitleLookup.title(stall.owner.id, player.uniqueId, StallAccessLayout.ROWS, plainTitle)
        } else plainTitle
        val gui = if (title == plainTitle) ChestGui(StallAccessLayout.ROWS, ComponentHolder.of(Component.text(title, MarketText.copper)))
            else ChestGui(StallAccessLayout.ROWS, title)
        val pane = StaticPane(9, StallAccessLayout.ROWS)
        val pages = when {
            section == "effects" -> effects(pane, player, id, settings, page)
            section == "blacklist" -> blacklist(pane, player, id, settings, page)
            section == "allies" -> allies(pane, player, id, page)
            section.startsWith("ally:") -> { ally(pane, player, id, section, settings); 1 }
            else -> { visitor(pane, player, id, settings); 1 }
        }
        footer(pane, player, id, section, page.coerceIn(0, pages - 1), pages)
        gui.addPane(Slot.fromXY(0, 0), pane)
        gui.blockItemTheft(); gui.show(player)
    }

    // ---- Toggle pages ------------------------------------------------------------------------------------

    private fun visitor(pane: StaticPane, player: Player, id: String, settings: StallAccessSettings) {
        pane.addItem(GuiItem(guide(labels.text("guide.flags.name"), labels.text("guide.flags.lore"))) { it.isCancelled = true },
            StallAccessLayout.GUIDE_X, StallAccessLayout.GUIDE_Y)
        StallAccessLayout.visitor.forEach { placed ->
            when (val toggle = placed.toggle) {
                is Toggle.Capability -> addToggle(pane, placed, toggle.capability.icon(), labels.capability(toggle.capability.name),
                    settings.visitorAllows(toggle.capability)) {
                    mutate(player, id, "flags") { it.copy(visitorFlags = it.visitorFlags + (toggle.capability to !it.visitorAllows(toggle.capability))) }
                }
                Toggle.IncomingPotions -> addToggle(pane, placed, Material.SPLASH_POTION, labels.text("potions.name"),
                    settings.allowIncomingPotions) {
                    mutate(player, id, "flags") { it.copy(allowIncomingPotions = !it.allowIncomingPotions) }
                }
                Toggle.MobBuckets -> addToggle(pane, placed, Material.AXOLOTL_BUCKET, labels.text("mob_buckets.name"),
                    settings.allowMobBuckets) {
                    mutate(player, id, "flags") { it.copy(allowMobBuckets = !it.allowMobBuckets) }
                }
            }
        }
    }

    private fun ally(pane: StaticPane, player: Player, id: String, section: String, settings: StallAccessSettings) {
        val ally = section.removePrefix("ally:")
        val name = guildNames[ally] ?: labels.text("guild.unknown")
        pane.addItem(GuiItem(guide(name, labels.text("guide.ally.lore"))) { it.isCancelled = true },
            StallAccessLayout.GUIDE_X, StallAccessLayout.GUIDE_Y)
        val grants = settings.allies[ally].orEmpty()
        StallAccessLayout.ally.forEach { placed ->
            val capability = (placed.toggle as? Toggle.Capability)?.capability ?: return@forEach
            addToggle(pane, placed, capability.icon(), labels.capability(capability.name), capability in grants) {
                mutate(player, id, section) {
                    val next = toggle(it.allies[ally].orEmpty(), capability)
                    it.copy(allies = if (next.isEmpty()) it.allies - ally else it.allies + (ally to next))
                }
            }
        }
    }

    /** The setting's icon, with its Allowed/Blocked pane directly below; clicking either flips it. */
    private fun addToggle(pane: StaticPane, placed: StallAccessLayout.Placed, icon: Material, name: String, allowed: Boolean, flip: () -> Unit) {
        val hint = labels.text(if (allowed) "toggle.click_block" else "toggle.click_allow")
        val state = labels.state(allowed)
        val stateColor = if (allowed) MarketText.sage else MarketText.crimson
        pane.addItem(clickable(item(icon, name, MarketText.copper, listOf(state to stateColor, hint to MarketText.muted)), flip), placed.x, placed.y)
        val indicator = if (allowed) Material.LIME_STAINED_GLASS_PANE else Material.RED_STAINED_GLASS_PANE
        pane.addItem(clickable(item(indicator, state, stateColor, listOf(name to MarketText.cream, hint to MarketText.muted)), flip), placed.x, placed.y + 1)
    }

    // ---- List pages ---------------------------------------------------------------------------------------

    private fun effects(pane: StaticPane, player: Player, id: String, settings: StallAccessSettings, page: Int): Int {
        val types = PotionEffectType.values().sortedBy { labels.effect(it.name) }
        val pages = StallAccessLayout.pages(types.size, StallAccessLayout.GRID_PER_PAGE)
        val current = page.coerceIn(0, pages - 1)
        types.drop(current * StallAccessLayout.GRID_PER_PAGE).take(StallAccessLayout.GRID_PER_PAGE).forEachIndexed { i, type ->
            val allowed = type.name !in settings.blockedEffects
            val (x, y) = StallAccessLayout.gridSlot(i, 0)
            pane.addItem(clickable(effectIcon(type, allowed)) {
                mutate(player, id, "effects", current) { it.copy(blockedEffects = toggle(it.blockedEffects, type.name)) }
            }, x, y)
        }
        return pages
    }

    /** Allowed effects show as a potion in the effect's colour; blocked ones as an empty bottle. */
    private fun effectIcon(type: PotionEffectType, allowed: Boolean): ItemStack {
        val name = labels.effect(type.name)
        val hint = labels.text(if (allowed) "toggle.click_block" else "toggle.click_allow")
        val stack = item(if (allowed) Material.POTION else Material.GLASS_BOTTLE, name, MarketText.copper,
            listOf(labels.state(allowed) to (if (allowed) MarketText.sage else MarketText.crimson), hint to MarketText.muted))
        if (allowed) stack.editMeta(PotionMeta::class.java) { meta ->
            meta.color = type.color
            meta.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP)
        }
        return stack
    }

    private fun blacklist(pane: StaticPane, player: Player, id: String, settings: StallAccessSettings, page: Int): Int {
        pane.addItem(clickable(item(Material.NAME_TAG, labels.text("blacklist.add"), MarketText.copper,
            listOf(labels.text("guide.blacklist.lore") to MarketText.muted))) {
            player.closeInventory(); player.sendMessage(Component.text(labels.text("blacklist.command", "stall" to id), MarketText.cream))
        }, StallAccessLayout.BLACKLIST_ADD_X, 0)
        val blocked = settings.blacklist.sortedBy { it.toString() }
        val pages = StallAccessLayout.pages(blocked.size, StallAccessLayout.BLACKLIST_PER_PAGE)
        val current = page.coerceIn(0, pages - 1)
        if (blocked.isEmpty()) {
            pane.addItem(GuiItem(item(Material.PAPER, labels.text("blacklist.none"), MarketText.cream)) { it.isCancelled = true }, 4, 2)
        }
        blocked.drop(current * StallAccessLayout.BLACKLIST_PER_PAGE).take(StallAccessLayout.BLACKLIST_PER_PAGE).forEachIndexed { i, uuid ->
            val number = current * StallAccessLayout.BLACKLIST_PER_PAGE + i + 1
            val name = labels.player(org.bukkit.Bukkit.getOfflinePlayer(uuid).name, number)
            val (x, y) = StallAccessLayout.gridSlot(i, 1)
            pane.addItem(clickable(item(Material.PLAYER_HEAD, labels.text("player.unblock", "name" to name), MarketText.copper)) {
                mutate(player, id, "blacklist", current) { it.copy(blacklist = it.blacklist - uuid) }
            }, x, y)
        }
        return pages
    }

    private fun allies(pane: StaticPane, player: Player, id: String, page: Int): Int {
        val entries = guildNames.entries.toList()
        val pages = StallAccessLayout.pages(entries.size, StallAccessLayout.GRID_PER_PAGE)
        val current = page.coerceIn(0, pages - 1)
        if (entries.isEmpty()) {
            pane.addItem(GuiItem(item(Material.PAPER, labels.text("allies.none"), MarketText.cream,
                listOf(labels.text("guide.allies.lore") to MarketText.muted))) { it.isCancelled = true }, 4, 2)
        }
        entries.drop(current * StallAccessLayout.GRID_PER_PAGE).take(StallAccessLayout.GRID_PER_PAGE).forEachIndexed { i, (guildId, name) ->
            val (x, y) = StallAccessLayout.gridSlot(i, 0)
            pane.addItem(clickable(item(Material.SHIELD, labels.text("guild.configure", "name" to name), MarketText.copper)) {
                open(player, id, "ally:$guildId")
            }, x, y)
        }
        return pages
    }

    private fun refreshAllyNames(id: String, settings: StallAccessSettings) {
        guildNames.clear()
        val stall = index.cached(id) ?: return
        guilds.listGuilds().filter { guild -> guilds.areAllied(stall.owner.id, guild.id) || guild.id in settings.allies }
            .forEachIndexed { number, guild -> guildNames[guild.id] = labels.guild(guild.name, number + 1) }
    }

    // ---- Footer -------------------------------------------------------------------------------------------

    private fun footer(pane: StaticPane, player: Player, id: String, section: String, page: Int, pages: Int) {
        val y = StallAccessLayout.FOOTER_Y
        val tabSection = if (section.startsWith("ally:")) "allies" else section.takeIf { it in setOf("effects", "blacklist", "allies") } ?: "flags"
        fun tab(x: Int, icon: Material, key: String, target: String) {
            val current = tabSection == target
            val stack = item(icon, labels.text("navigation.$key"), if (current) MarketText.gold else MarketText.copper,
                if (current) listOf(labels.text("navigation.current") to MarketText.sage) else emptyList(), glint = current)
            pane.addItem(clickable(stack) { open(player, id, target) }, x, y)
        }
        tab(StallAccessLayout.FLAGS_X, Material.OAK_DOOR, "flags", "flags")
        tab(StallAccessLayout.EFFECTS_X, Material.POTION, "effects", "effects")
        tab(StallAccessLayout.BLACKLIST_X, Material.BARRIER, "blacklist", "blacklist")
        tab(StallAccessLayout.ALLIES_X, Material.SHIELD, "allies", "allies")
        if (section.startsWith("ally:")) {
            pane.addItem(clickable(item(Material.ARROW, labels.text("navigation.back"), MarketText.copper)) { open(player, id, "allies") },
                StallAccessLayout.MIDDLE_X, y)
        } else if (pages > 1) {
            pane.addItem(GuiItem(item(Material.PAPER, labels.text("navigation.page", "page" to page + 1, "pages" to pages), MarketText.cream)) {
                it.isCancelled = true
            }, StallAccessLayout.MIDDLE_X, y)
        }
        if (page > 0) pane.addItem(clickable(item(Material.ARROW, labels.text("navigation.previous"), MarketText.copper)) {
            open(player, id, section, page - 1)
        }, StallAccessLayout.PREVIOUS_X, y)
        if (page + 1 < pages) pane.addItem(clickable(item(Material.ARROW, labels.text("navigation.next"), MarketText.copper)) {
            open(player, id, section, page + 1)
        }, StallAccessLayout.NEXT_X, y)
    }

    // ---- Shared -------------------------------------------------------------------------------------------

    private fun mutate(player: Player, id: String, section: String, page: Int = 0, change: (StallAccessSettings) -> StallAccessSettings) {
        runCatching { service.edit(player.uniqueId, id, change) }
            .onSuccess { policy -> index.cached(id)?.let { projection.apply(it, policy) } }
            .onFailure { player.sendMessage(Component.text(StallAccessUi.failure("menu stall=$id actor=${player.uniqueId}", it), MarketText.error)) }
        open(player, id, section, page)
    }

    private fun guide(name: String, lore: String): ItemStack =
        item(Material.BOOK, name, MarketText.gold, wrap(lore).map { it to MarketText.cream })

    private fun item(icon: Material, name: String, color: TextColor, lore: List<Pair<String, TextColor>> = emptyList(), glint: Boolean = false): ItemStack {
        val stack = ItemStack(icon)
        stack.editMeta { meta ->
            meta.displayName(Component.text(name, color).decoration(TextDecoration.ITALIC, false))
            if (lore.isNotEmpty()) meta.lore(lore.map { (line, c) -> Component.text(line, c).decoration(TextDecoration.ITALIC, false) })
            if (glint) {
                meta.addEnchant(Enchantment.UNBREAKING, 1, true)
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS)
            }
        }
        return stack
    }

    private fun clickable(stack: ItemStack, select: () -> Unit): GuiItem =
        GuiItem(stack) { event -> event.isCancelled = true; if (event.isLeftClick) select() }

    private fun StallCapability.icon(): Material = when (this) {
        StallCapability.ENTRY -> Material.OAK_DOOR
        StallCapability.TRADE -> Material.RAW_GOLD
        StallCapability.ANVIL -> Material.ANVIL
        StallCapability.LECTERN -> Material.LECTERN
        StallCapability.DOORS -> Material.IRON_DOOR
        StallCapability.BUTTONS -> Material.STONE_BUTTON
        StallCapability.LEVERS -> Material.LEVER
        StallCapability.ITEM_PICKUP -> Material.HOPPER
        StallCapability.CHESTS -> Material.CHEST
        StallCapability.STOCK -> Material.BARREL
        StallCapability.PRICES -> Material.GOLD_NUGGET
    }

    private fun <T> toggle(values: Set<T>, value: T): Set<T> = if (value in values) values - value else values + value

    companion object {
        /** Splits a guide sentence into tooltip lines of about [width] characters. */
        internal fun wrap(text: String, width: Int = 36): List<String> = text.split(' ').filter { it.isNotEmpty() }
            .fold(mutableListOf<String>()) { lines, word ->
                if (lines.isEmpty() || lines.last().length + 1 + word.length > width) lines.add(word)
                else lines[lines.lastIndex] = lines.last() + " " + word
                lines
            }
    }
}
