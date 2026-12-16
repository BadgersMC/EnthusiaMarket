package net.badgersmc.em.infrastructure.commands

import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.RequiredArgumentBuilder
import com.mojang.brigadier.suggestion.SuggestionProvider
import com.mojang.brigadier.tree.LiteralCommandNode
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents
import net.badgersmc.em.application.MarketSearchQuery
import net.badgersmc.em.application.MusicDiscTitle
import net.badgersmc.em.application.ShopSearchService.SearchMode
import net.badgersmc.em.interaction.gui.MarketDirectoryMenu
import net.badgersmc.em.interaction.gui.title
import net.badgersmc.em.application.PriceTickerService
import net.badgersmc.em.application.ShopSearchService
import net.badgersmc.em.application.ItemStackSerializer
import net.badgersmc.em.domain.shop.ShopRepository
import net.badgersmc.em.domain.shop.ShopTransactionRepository
import net.badgersmc.em.domain.stall.StallRepository
import net.badgersmc.em.interaction.gui.SearchResultsMenu
import net.badgersmc.nexus.i18n.LangService
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin

/**
 * Registers `/finditem [query]` as a top-level Paper Brigadier command with
 * shared search tab completion.  Bypasses Nexus because its @Subcommand
 * annotation does not support empty subcommand names.
 */
object FindItemRegistrar {

    fun register(plugin: Plugin, suggestions: SuggestionProvider<CommandSourceStack>, nexus: net.badgersmc.nexus.core.NexusContext) {
        plugin.lifecycleManager.registerEventHandler(LifecycleEvents.COMMANDS) { event ->
            val shopRepo = nexus.getBean(ShopRepository::class)
            val transactions = nexus.getBean(ShopTransactionRepository::class)
            val stallRepo = nexus.getBean(StallRepository::class)
            val lang = nexus.getBean(LangService::class)
            val searchService = nexus.getBean(ShopSearchService::class)

            // A null query is an unfiltered directory request, including uncategorized items.
            fun search(player: Player, label: String, query: MarketSearchQuery?, mode: SearchMode,
                       back: ((Player) -> Unit)? = null) {
                Bukkit.getScheduler().runTaskAsynchronously(plugin) { _ ->
                    val candidates = shopRepo.all().filter { it.searchEnabled }
                    val ticker = query?.let { searchService.tickerMaterial(it) }?.let {
                        PriceTickerService.compute(it.name, transactions)
                    }
                    Bukkit.getScheduler().runTask(plugin) { _ ->
                        if (!player.isOnline) return@runTask
                        val results = candidates.mapNotNull { shop ->
                            val item = ItemStackSerializer.deserialize(shop.sellItem) ?: return@mapNotNull null
                            if (query == null) {
                                SearchResultsMenu.Result(shop, item.type, false, MusicDiscTitle.customTitle(item))
                            } else {
                                searchService.findMatch(shop.searchEnabled, item, query)?.let {
                                    SearchResultsMenu.Result(shop, it.material, it.nested, it.track)
                                }
                            }
                        }
                        if (results.isEmpty()) {
                            player.sendMessage(lang.msg("shop.cmd.search.none", "query" to label))
                            return@runTask
                        }
                        SearchResultsMenu(results, label, lang, stallRepo, ticker, mode = mode, back = back,
                            navigate = nexus.getBean(net.badgersmc.em.infrastructure.listeners.FinderTrailService::class)::start,
                        ).open(player)
                    }
                }
            }

            fun directory(player: Player) {
                MarketDirectoryMenu { category, mode ->
                    val query = category?.let { MarketSearchQuery(it.name, MarketSearchQuery.Mode.CATEGORY) }
                    search(player, category?.title() ?: "Market", query, mode, ::directory)
                }.open(player)
            }

            val node = command(suggestions, lang, ::directory) { player, label, query, mode ->
                search(player, label, query, mode, if (query == null) ::directory else null)
            }
            event.registrar().register(node, "Search for items in the market")
        }
    }

    internal fun command(
        suggestions: SuggestionProvider<CommandSourceStack>,
        lang: LangService,
        directory: (Player) -> Unit,
        search: (Player, String, MarketSearchQuery?, SearchMode) -> Unit,
    ): LiteralCommandNode<CommandSourceStack> {
        fun queryArgument(mode: SearchMode) =
            RequiredArgumentBuilder.argument<CommandSourceStack, String>("query", MarketSearchArgumentRegistration.argumentType())
                .suggests(suggestions)
                .executes { ctx ->
                    val query = StringArgumentType.getString(ctx, "query")
                    val sender = ctx.source.sender
                    val player = sender as? Player ?: run {
                        sender.sendRichMessage("<#FFD0C6>Players only")
                        return@executes 0
                    }
                    val parsed = MarketSearchQuery.parse(query)
                    if (parsed == null) {
                        player.sendMessage(lang.msg("shop.cmd.search.unknown_item", "query" to query))
                        return@executes 0
                    }
                    search(player, query, parsed, mode)
                    1
                }

        return Commands.literal("finditem")
            .requires { src -> src.sender.hasPermission("enthusiamarket.shop.use") }
            .executes { ctx ->
                val player = ctx.source.sender as? Player ?: return@executes 0
                directory(player)
                1
            }
            .then(Commands.literal("buy")
                .executes { ctx ->
                    val player = ctx.source.sender as? Player ?: return@executes 0
                    search(player, "Buy Orders", null, SearchMode.BUY)
                    1
                }
                .then(queryArgument(SearchMode.BUY)))
            .then(queryArgument(SearchMode.ANY))
            .build()
    }
}
