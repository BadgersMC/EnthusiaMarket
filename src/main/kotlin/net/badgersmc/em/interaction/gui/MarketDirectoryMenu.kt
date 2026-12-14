package net.badgersmc.em.interaction.gui

import com.github.stefvanschie.inventoryframework.adventuresupport.ComponentHolder
import com.github.stefvanschie.inventoryframework.gui.GuiItem
import com.github.stefvanschie.inventoryframework.gui.type.ChestGui
import com.github.stefvanschie.inventoryframework.pane.StaticPane
import com.github.stefvanschie.inventoryframework.pane.util.Slot
import net.badgersmc.em.application.SearchCategory
import net.badgersmc.em.application.ShopSearchService.SearchMode
import net.badgersmc.em.interaction.MarketText
import net.badgersmc.em.interaction.Menu
import net.badgersmc.em.interaction.blockItemTheft
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

internal class MarketDirectoryMenu(private val browse: (SearchCategory?, SearchMode) -> Unit) : Menu {
    private val categories = listOf(
        SearchCategory.WOOD to Material.OAK_LOG,
        SearchCategory.STONE to Material.STONE_BRICKS,
        SearchCategory.BUILDING to Material.BRICKS,
        SearchCategory.DECORATION to Material.PAINTING,
        SearchCategory.WOOL to Material.WHITE_WOOL,
        SearchCategory.DYES to Material.PURPLE_DYE,
        SearchCategory.LIGHTING to Material.TORCH,
        SearchCategory.FOLIAGE to Material.OAK_SAPLING,
        SearchCategory.FLOWERS to Material.POPPY,
        SearchCategory.FARMING to Material.WHEAT,
        SearchCategory.FOOD to Material.GOLDEN_APPLE,
        SearchCategory.DROPS to Material.BONE,
        SearchCategory.ORES to Material.DIAMOND,
        SearchCategory.ORE_BLOCKS to Material.GOLD_BLOCK,
        SearchCategory.TOOLS to Material.DIAMOND_PICKAXE,
        SearchCategory.WEAPONS to Material.DIAMOND_SWORD,
        SearchCategory.ARMOR to Material.GOLDEN_CHESTPLATE,
        SearchCategory.COMBAT to Material.BOW,
        SearchCategory.ENCHANTING to Material.ENCHANTED_BOOK,
        SearchCategory.POTIONS to Material.POTION,
        SearchCategory.BREWING to Material.BLAZE_POWDER,
        SearchCategory.MATERIALS to Material.IRON_INGOT,
        SearchCategory.REDSTONE to Material.REDSTONE,
        SearchCategory.WORKSTATIONS to Material.CRAFTING_TABLE,
        SearchCategory.TRANSPORT to Material.RAIL,
        SearchCategory.STORAGE to Material.CHEST_MINECART,
        SearchCategory.SHULKER to Material.SHULKER_SHELL,
        SearchCategory.DISCS to Material.MUSIC_DISC_CAT,
    )

    override fun open(player: Player) {
        val title = Component.text("Enthusia", MarketText.copper).append(Component.text(" ✦ Market", MarketText.gold))
        val gui = ChestGui(6, ComponentHolder.of(title))
        val pane = StaticPane(9, 6)
        fun button(x: Int, y: Int, icon: Material, label: String, hint: String, action: () -> Unit) {
            val item = ItemStack(icon)
            val meta = requireNotNull(item.itemMeta)
            meta.displayName(Component.text(label, MarketText.gold).decoration(TextDecoration.ITALIC, false))
            meta.lore(listOf(Component.text(hint, MarketText.cream).decoration(TextDecoration.ITALIC, false)))
            item.itemMeta = meta
            pane.addItem(GuiItem(item) {
                it.isCancelled = true
                action()
            }, x, y)
        }
        button(2, 0, Material.EMERALD, "For Sale", "Browse all stocked sale shops") { browse(null, SearchMode.SELL) }
        button(4, 0, Material.BOOK, "All Listings", "Browse sales, trades and buy orders") { browse(null, SearchMode.ANY) }
        button(6, 0, Material.NAME_TAG, "Buy Orders", "Find shops buying your items") { browse(null, SearchMode.BUY) }
        categories.forEachIndexed { i, (category, icon) ->
            button(1 + i % 7, 1 + i / 7, icon, category.title(), "View items for sale") {
                browse(category, SearchMode.SELL)
            }
        }
        button(4, 5, Material.BARRIER, "Close", "Leave the market directory") { player.closeInventory() }
        gui.addPane(Slot.fromXY(0, 0), pane)
        gui.blockItemTheft()
        gui.show(player)
    }
}

internal fun SearchCategory.title() = key.split('_').joinToString(" ") { it.replaceFirstChar(Char::uppercaseChar) }
