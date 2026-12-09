package net.badgersmc.em.infrastructure.commands

import net.badgersmc.em.interaction.EmergencyShopPreview
import net.badgersmc.em.interaction.MarketText
import net.badgersmc.em.application.AuctionLifecycleService
import net.badgersmc.em.application.AuctionResult
import net.badgersmc.em.application.ImportStallsService
import net.badgersmc.em.application.LimitResolutionService
import net.badgersmc.em.application.MassAuctionResult
import net.badgersmc.em.application.SellOfferService
import net.badgersmc.em.application.ShopSignRenderer
import net.badgersmc.em.application.StallConversionService
import net.badgersmc.em.application.StallEvictionService
import net.badgersmc.em.application.StallMemberService
import net.badgersmc.em.application.StallOwnershipCounter
import net.badgersmc.em.application.StallSellbackService
import net.badgersmc.em.domain.ports.RegionMemberSync
import net.badgersmc.em.domain.ports.RegionProvisioner
import net.badgersmc.em.domain.stall.OwnerType
import net.badgersmc.em.domain.stall.StallState
import net.badgersmc.em.config.EnthusiaMarketConfig
import net.badgersmc.em.domain.auction.AuctionId
import net.badgersmc.em.domain.auction.AuctionRepository
import net.badgersmc.em.domain.stall.StallId
import net.badgersmc.em.domain.stall.StallRepository
import net.badgersmc.em.domain.shop.ShopRepository
import net.badgersmc.em.infrastructure.bedrock.PlayerNameResolver
import net.badgersmc.nexus.i18n.LangService
import net.badgersmc.em.application.GuildTradePolicyService
import net.badgersmc.em.domain.guild.tradePolicyScope
import net.badgersmc.em.domain.ports.GuildProvider
import net.badgersmc.em.interaction.gui.AuctionBrowserMenu
import net.badgersmc.em.interaction.gui.GuildTradePolicyMenu
import net.badgersmc.nexus.commands.annotations.Arg
import net.badgersmc.nexus.commands.annotations.Command
import net.badgersmc.nexus.commands.annotations.Context
import net.badgersmc.nexus.config.ConfigManager
import net.badgersmc.nexus.paper.commands.annotations.Permission
import net.badgersmc.nexus.paper.commands.annotations.Subcommand
import net.badgersmc.nexus.paper.commands.annotations.Suggests
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import net.badgersmc.nexus.scheduler.NexusScheduler
import org.bukkit.Bukkit
import org.bukkit.plugin.java.JavaPlugin
import java.util.UUID
import java.time.Instant
import net.badgersmc.em.interaction.MarketTime
import net.badgersmc.em.websync.WebsiteSyncService
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import java.io.IOException
import java.nio.file.Files
import java.util.logging.Level

@Command(name = "em", description = "EnthusiaMarket administrative commands", aliases = ["enthusiamarket"])
@Suppress("LongParameterList", "TooManyFunctions", "LargeClass")
class AdminCommands(
    private val service: ImportStallsService,
    private val stalls: StallRepository,
    private val config: EnthusiaMarketConfig,
    private val auctionService: AuctionLifecycleService,
    private val configManager: ConfigManager,
    private val auctions: AuctionRepository,
    private val plugin: JavaPlugin,
    private val lang: LangService,
    private val nexusScheduler: NexusScheduler,
    private val stallMembers: StallMemberService,
    private val sellOffers: SellOfferService,
    private val sellback: StallSellbackService,
    private val regionMembers: RegionMemberSync,
    private val regionProvisioner: RegionProvisioner,
    private val entityCounter: net.badgersmc.em.application.StallEntityCounter,
    private val regionProvider: net.badgersmc.em.domain.ports.RegionProvider,
    private val stallInfo: net.badgersmc.em.application.StallInfoService,
    private val particleBorders: net.badgersmc.em.application.ParticleBorderService,
    private val stallEviction: StallEvictionService,
    private val limits: LimitResolutionService,
    private val ownership: StallOwnershipCounter,
    private val policyService: GuildTradePolicyService,
    private val guildProvider: GuildProvider,
    private val rentResync: net.badgersmc.em.application.RentTermsResyncService,
    private val shopRepository: ShopRepository,
    private val signRenderer: ShopSignRenderer,
    private val maintenanceFreeze: net.badgersmc.em.application.MaintenanceFreezeService,
    private val playerNameResolver: PlayerNameResolver,
    private val pricing: net.badgersmc.em.application.StallVolumePricingService? = null,
    private val websiteSync: WebsiteSyncService? = null,
    private val bulkRentExtension: net.badgersmc.em.application.BulkRentExtensionService? = null,
    private val mutationGate: net.badgersmc.em.domain.ports.MarketMutationGate =
        net.badgersmc.em.domain.ports.MarketMutationGate.Open,
    private val lotImport: AuctionLotImport = AuctionLotImport(),
    private val regionEditor: net.badgersmc.em.infrastructure.listeners.StallRegionEditor? = null,
    private val purchaseSignPriceImporter: net.badgersmc.em.application.PurchaseSignPriceImporter? = null,
    private val purchaseSignRefresh: net.badgersmc.em.infrastructure.listeners.PurchaseSignRefreshListener? = null,
    private val stallConversion: StallConversionService? = null,
) {
    /** Pending `/em sellback` confirmations keyed on (player, stall). */
    private val pendingSellbacks =
        java.util.concurrent.ConcurrentHashMap<Pair<UUID, String>, java.time.Instant>()
    private val sellbackConfirmWindow: java.time.Duration = java.time.Duration.ofSeconds(30)

    @Subcommand("limit")
    @Permission("enthusiamarket.stall.info")
    fun limitInfo(@Context sender: CommandSender) {
        val player = sender as? Player ?: run { sender.sendMessage(lang.msg("shop.cmd.players_only")); return }
        val eff = limits.effectiveLimits(player.uniqueId)
        val counts = ownership.counts(player.uniqueId)
        player.sendMessage(lang.msg("admin.limit.header"))
        val totalCap = capLabel(eff.total)
        player.sendMessage(lang.msg("admin.limit.total", "used" to counts.total, "cap" to totalCap))
        for ((kind, cap) in eff.regionkinds) {
            player.sendMessage(lang.msg("admin.limit.kind", "kind" to kind, "used" to (counts.byKind[kind] ?: 0), "cap" to capLabel(cap)))
        }
    }

    private fun capLabel(cap: Int): String =
        if (cap < 0) net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
            .serialize(lang.msg("admin.limit.unlimited"))
        else cap.toString()

    @Subcommand("import")
    @Permission("enthusiamarket.admin.import")
    fun import(@Context sender: CommandSender) {
        val r = service.import(config.market.world, config.market.regionPrefix)
        sender.sendMessage(
            lang.msg(
                "admin.import.result",
                "created" to r.created,
                "skipped" to r.skipped,
                "provisioned" to r.provisioned,
                KEY_WORLD to config.market.world,
                KEY_REGION_PREFIX to config.market.regionPrefix
            )
        )
    }

    @Subcommand("sign prices import")
    @Permission("enthusiamarket.admin.signprices")
    fun importSignPrices(@Context sender: CommandSender, @Arg("file") fileName: String) {
        val updated = try {
            requireNotNull(purchaseSignPriceImporter) { "Price-sheet importer is unavailable" }.importFile(fileName)
        } catch (failure: Exception) {
            sender.sendMessage("Price sheet was not applied: ${failure.message ?: "invalid data"}")
            return
        }
        try {
            requireNotNull(purchaseSignRefresh) { "Purchase-sign refresh service is unavailable" }.refreshPrices(updated)
            sender.sendMessage("Updated prices on ${updated.size} purchase signs across ${updated.map { it.stallId }.distinct().size} stalls.")
        } catch (failure: Exception) {
            sender.sendMessage("Prices were saved, but sign refresh failed: ${failure.message ?: "unknown error"}")
        }
    }

    @Subcommand("rent resync")
    @Permission("enthusiamarket.admin.reload")
    fun rentResync(@Context sender: CommandSender) {
        // Push the current config default rent terms onto every existing stall. Needed after a
        // rent-config change (e.g. formula → flat) because terms are snapshotted per-stall at import.
        val n = rentResync.resync()
        sender.sendMessage(lang.msg("admin.rent.resync.result", "count" to n))
    }

    @Subcommand("rent extendall")
    @Permission("enthusiamarket.admin.rent")
    fun rentExtendAll(
        @Context sender: CommandSender,
        @Arg("duration") @Suggests("rentDurations") duration: String,
    ) {
        val parsed = parseBulkRentDuration(duration)
        if (parsed == null) {
            sender.sendMessage(
                lang.msg("admin.rent.extendall.invalid_duration", "duration" to duration)
            )
            return
        }

        val service = bulkRentExtension
        if (service == null) {
            sender.sendMessage(lang.msg("admin.rent.extendall.unavailable"))
            return
        }

        val report = service.extendAll(parsed, Instant.now())
        sender.sendMessage(
            lang.msg(
                "admin.rent.extendall.result",
                "duration" to MarketTime.duration(parsed),
                "updated" to report.updated,
                "recovered" to report.recovered,
                "skipped" to report.skipped,
                "failed" to report.failed,
            )
        )
    }

    private fun parseBulkRentDuration(raw: String): java.time.Duration? {
        val match = BULK_RENT_DURATION.matchEntire(raw) ?: return null
        val amount = match.groupValues[1].toLongOrNull() ?: return null
        return runCatching {
            when (match.groupValues[2]) {
                "m" -> java.time.Duration.ofMinutes(amount)
                "h" -> java.time.Duration.ofHours(amount)
                "d" -> java.time.Duration.ofDays(amount)
                else -> return null
            }
        }.getOrNull()
    }

    @Subcommand("pricing preview")
    @Permission("enthusiamarket.admin.reload")
    fun pricingPreview(@Context sender: CommandSender) {
        // Dry-run: show each stall's region volume and the rent the current pricing config
        // would compute, WITHOUT writing anything. Lets operators eyeball the variance before
        // flipping pricing.enabled or running /em pricing apply.
        val service = pricing ?: run {
            sender.sendMessage(lang.msg("admin.pricing.unavailable"))
            return
        }
        val rows = service.preview(config.market.world, config.market.regionPrefix)
        if (rows.isEmpty()) {
            sender.sendMessage(
                lang.msg(
                    "admin.pricing.preview.empty",
                    KEY_WORLD to config.market.world,
                    KEY_REGION_PREFIX to config.market.regionPrefix,
                )
            )
            return
        }
        sender.sendMessage(lang.msg("admin.pricing.preview.header", "count" to rows.size))
        for (row in rows) {
            sender.sendMessage(
                lang.msg(
                    "admin.pricing.preview.row",
                    "stall" to row.stallId,
                    "volume" to row.volume,
                    "rent" to row.computedRent,
                )
            )
        }
    }

    @Subcommand("pricing apply")
    @Permission("enthusiamarket.admin.reload")
    fun pricingApply(@Context sender: CommandSender) {
        // Rewrite every stall's stored rent terms to the volume-computed flat amount.
        // Requires pricing.enabled=true in the config; otherwise a no-op.
        val service = pricing ?: run {
            sender.sendMessage(lang.msg("admin.pricing.unavailable"))
            return
        }
        val n = service.apply(config.market.world, config.market.regionPrefix)
        sender.sendMessage(lang.msg("admin.pricing.apply.result", "count" to n))
    }

    @Suppress("TooGenericExceptionCaught")
    @Subcommand("reload")
    @Permission("enthusiamarket.admin.reload")
    fun reload(@Context sender: CommandSender) {
        try {
            configManager.reload(EnthusiaMarketConfig::class)
            lang.reload()
            sender.sendMessage(
                lang.msg(
                    "admin.reload.success",
                    KEY_WORLD to config.market.world,
                    KEY_REGION_PREFIX to config.market.regionPrefix
                )
            )
        } catch (e: Exception) {
            sender.sendMessage(lang.msg("admin.reload.failure", "reason" to (e.message ?: "unknown error")))
        }
    }

    @Subcommand("preview")
    fun preview(@Context sender: CommandSender, @Arg("stall") @Suggests("emergencyStalls") stall: String) =
        previewPage(sender, stall, 1)

    @Subcommand("preview")
    fun previewPage(@Context sender: CommandSender, @Arg("stall") @Suggests("emergencyStalls") stall: String,
                    @Arg("page") page: Int) {
        val target = stalls.findById(StallId(stall))
        val auction = if (target?.state == StallState.EMERGENCY_AUCTIONING) auctions.findOpenByStall(target.id) else null
        if (auction == null) sender.sendMessage(lang.msg("emergency_preview.unavailable"))
        else EmergencyShopPreview.send(EmergencyShopPreview.Request(sender, auction, page, auctions, lang))
    }

    @Subcommand("list")
    @Permission("enthusiamarket.admin.list")
    fun list(@Context sender: CommandSender) {
        if (sender is Player) {
            listPage(sender, 1)
            return
        }
        for (s in stalls.all()) {
            sender.sendMessage(
                lang.msg(
                    "admin.list.line",
                    "id" to s.id,
                    "state" to s.state,
                    "world" to s.world,
                    "region" to s.regionId
                )
            )
        }
    }

    @Subcommand("list page")
    @Permission("enthusiamarket.admin.list")
    fun listPage(@Context sender: CommandSender, @Arg("page") @Suggests("directoryPages") page: Int) {
        StallDirectory(lang).send(sender, stalls.all(), page)
    }

    @Subcommand("auction start")
    @Permission("enthusiamarket.admin")
    fun auctionStart(
        @Context sender: CommandSender,
        @Arg("stall") @Suggests("stallIds") stall: String,
        @Arg("price") @Suggests("startingBids") price: Long,
        @Arg("duration") @Suggests("auctionDurations") duration: String? = null
    ) {
        val player = sender as? Player ?: run { sender.sendMessage(lang.msg("command.players_only")); return }
        val component = when (val result = auctionService.createAuction(
            StallId(stall), player.uniqueId, price, duration
        )) {
            is AuctionResult.Success -> lang.msg(
                "admin.auction.start.success",
                "stall" to result.auction.stallId,
                "starting_bid" to result.auction.startingBid
            )
            is AuctionResult.Failure -> lang.msg("admin.auction.start.failure", "reason" to result.reason)
            is AuctionResult.NotFound -> lang.msg("admin.auction.start.not_found")
        }
        sender.sendMessage(component)
    }

    @Subcommand("bid")
    @Permission("enthusiamarket.auction.bid")
    fun bid(
        @Context sender: CommandSender,
        @Arg("auction") @Suggests("openAuctionStalls") auction: String,
        @Arg("amount") @Suggests("nextBid") amount: Long
    ) {
        val player = sender as? Player ?: run { sender.sendMessage(lang.msg("command.players_only")); return }
        val component = when (val result = auctionService.placeBid(AuctionId(auction), player.uniqueId, amount,
            player.address?.address?.hostAddress ?: "unknown")) {
            is AuctionResult.Success -> lang.msg(
                "admin.bid.success",
                "amount" to (result.auction.highBid?.amount ?: amount),
                "stall" to result.auction.stallId.value
            )
            is AuctionResult.Failure -> lang.msg("admin.bid.failure", "reason" to result.reason)
            is AuctionResult.NotFound -> lang.msg("admin.bid.not_found")
        }
        sender.sendMessage(component)
    }

    @Subcommand("bidguild")
    @Permission("enthusiamarket.auction.bid")
    fun bidGuild(
        @Context sender: CommandSender,
        @Arg("auction") @Suggests("openAuctionStalls") auction: String,
        @Arg("amount") @Suggests("nextBid") amount: Long,
        @Arg("guild") @Suggests("bidGuilds") guild: GuildBidArgument? = null,
    ) {
        val player = sender as? Player ?: return
        val eligible = auctionService.eligibleGuilds(player.uniqueId)
        val selected = selectBidGuild(eligible, guild?.value)
        if (selected == null) {
            sender.sendMessage(lang.msg("admin.bid.failure", "reason" to "Choose an eligible guild by name or ID: ${eligible.joinToString { it.name }}"))
            return
        }
        val result = auctionService.placeBid(AuctionId(auction), net.badgersmc.em.application.AuctionLifecycleService.BidRequest(player.uniqueId, amount,
            player.address?.address?.hostAddress ?: "unknown", selected.id))
        sendGuildBidResult(sender, result, amount)
    }

    private fun selectBidGuild(eligible: List<net.badgersmc.em.domain.ports.GuildProvider.GuildRef>, name: String?) =
        if (name == null) eligible.singleOrNull() else eligible.firstOrNull { it.id == name || it.name.equals(name, true) }

    private fun sendGuildBidResult(sender: CommandSender, result: AuctionResult, amount: Long) {
        sender.sendMessage(when (result) {
            is AuctionResult.Success -> lang.msg("admin.bid.success", "amount" to amount, "stall" to result.auction.stallId.value)
            is AuctionResult.Failure -> lang.msg("admin.bid.failure", "reason" to result.reason)
            AuctionResult.NotFound -> lang.msg("admin.bid.not_found")
        })
    }



    @Subcommand("auction preview")
    @Permission("enthusiamarket.admin")
    fun auctionPreview(
        @Context sender: CommandSender,
        @Arg("file") @Suggests("lotFiles") file: String,
        @Arg("round") @Suggests("roundExamples") round: String,
        @Arg("duration") @Suggests("auctionDurations") duration: String,
    ) = runLotCommand(sender) {
        val actor = AuctionLotImport.actor(sender)
        lotImport.discard(actor)
        AuctionLotImport.validateRound(round)
        val directory = plugin.dataFolder.toPath().resolve("auction-lots")
        Files.createDirectories(directory)
        val plan = auctionService.previewImportedLots(AuctionLotImport.read(directory, file), round, duration)
        val token = lotImport.remember(actor, plan)
        sendAuctionPreview(sender, plan, token)
    }

    private fun sendAuctionPreview(sender: CommandSender, plan: net.badgersmc.em.application.AuctionLotPlan, token: String) {
        sender.sendMessage(Component.text("Auction preview • ${plan.lots.size} lots", MarketText.gold))
        sender.sendMessage(Component.text("Opening round ${plan.round} • Duration ${MarketTime.duration(plan.duration)}", MarketText.gold))
        for ((stall, lot) in plan.lots) {
            sender.sendMessage(Component.text(
                "${stall.id.value} (${stall.world}/${stall.regionId}) • ${lot.minimumBid} raw gold minimum",
                MarketText.cream,
            ))
        }
        val command = "/em auction confirm $token"
        sender.sendMessage(Component.text("Review all lots, then run $command within 5 minutes.", MarketText.gold)
            .clickEvent(ClickEvent.suggestCommand(command)))
    }

    @Subcommand("auction confirm")
    @Permission("enthusiamarket.admin")
    fun auctionConfirm(@Context sender: CommandSender, @Arg("token") @Suggests("previewToken") token: String) = runLotCommand(sender) {
        val plan = lotImport.consume(AuctionLotImport.actor(sender), token)
        val ends = auctionService.openImportedLots(plan)
        announceAuctionBatch(plan.lots.size, plan.duration)
        val receipt = "Opened ${plan.lots.size} lots in opening round ${plan.round}. Scheduled close ${MarketTime.dateTime(ends)}."
        plugin.logger.info("${sender.name}: $receipt")
        sender.sendMessage(Component.text(receipt, MarketText.sage))
    }

    @Suppress("TooGenericExceptionCaught")
    private fun runLotCommand(sender: CommandSender, action: () -> Unit) {
        try {
            require(!maintenanceFreeze.isFrozen()) { "Market maintenance is active." }
            action()
        } catch (failure: IllegalArgumentException) {
            sender.sendMessage(Component.text(failure.message ?: "Invalid auction import.", MarketText.error))
        } catch (failure: IOException) {
            sender.sendMessage(Component.text("Could not read the UTF-8 auction CSV. Check the server log.", MarketText.error))
            plugin.logger.log(Level.WARNING, "Auction import file error", failure)
        } catch (failure: Exception) {
            sender.sendMessage(Component.text("Auction import failed. Check the server log and auction state.", MarketText.error))
            plugin.logger.log(Level.WARNING, "Auction import failed", failure)
        }
    }

    @Subcommand("auction startall")
    @Permission("enthusiamarket.admin")
    fun auctionStartAll(
        @Context sender: CommandSender,
        @Arg("price") @Suggests("startingBids") price: Long,
        @Arg("duration") @Suggests("auctionDurations") duration: String? = null,
        @Arg("batchSize") batchSize: Int? = null
    ) {
        val result = auctionService.startMassAuction(price, duration, batchSize)
        val component = when (result) {
            is MassAuctionResult.Report -> lang.msg(
                "admin.auction.startall.result",
                "created" to result.created,
                "skipped" to result.skipped,
                "errors" to result.errors,
                "remaining" to result.remaining
            )
            is MassAuctionResult.Invalid -> lang.msg("admin.auction.startall.failure", "reason" to result.reason)
        }
        if (result is MassAuctionResult.Report) announceAuctionBatch(result.created, result.duration)
        sender.sendMessage(component)
    }

    private fun announceAuctionBatch(count: Int, duration: java.time.Duration) {
        if (count == 0) return
        val key = if (count == 1) "auction.batch_live_single" else "auction.batch_live"
        Bukkit.broadcast(lang.msg(key, "count" to count, "duration" to MarketTime.duration(duration)))
    }

    @Subcommand("auctions")
    @Permission("enthusiamarket.auction.list")
    fun auctionsBrowse(@Context sender: CommandSender) {
        if (sender !is Player) {
            sender.sendMessage(lang.msg("command.players_only"))
            return
        }
        AuctionBrowserMenu(auctions, stalls, auctionService, nexusScheduler, lang, regionProvider).open(sender)
    }

    @Subcommand("auction cancel")
    @Permission("enthusiamarket.admin")
    fun auctionCancel(
        @Context sender: CommandSender,
        @Arg("auction") @Suggests("openAuctionIds") auction: String
    ) {
        val player = sender as? Player ?: run { sender.sendMessage(lang.msg("command.players_only")); return }
        val component = when (val result = auctionService.cancelAuction(AuctionId(auction), player.uniqueId)) {
            is AuctionResult.Success -> lang.msg("admin.auction.cancel.success", "stall" to result.auction.stallId.value)
            is AuctionResult.Failure -> lang.msg("admin.auction.cancel.failure", "reason" to result.reason)
            is AuctionResult.NotFound -> lang.msg("admin.auction.cancel.not_found")
        }
        sender.sendMessage(component)
    }

    @Subcommand("auction cancelall")
    @Permission("enthusiamarket.admin")
    fun auctionCancelAll(@Context sender: CommandSender) {
        val count = auctionService.cancelAllAuctions()
        sender.sendMessage(lang.msg("admin.auction.cancelall.done", "count" to count))
    }

    @Subcommand("auction extend")
    @Permission("enthusiamarket.admin")
    fun auctionExtend(
        @Context sender: CommandSender,
        @Arg("auction") @Suggests("openAuctionIds") auction: String,
        @Arg("duration") @Suggests("auctionDurations") duration: String,
    ) {
        val component = when (val result = auctionService.extendAuction(AuctionId(auction), duration)) {
            is AuctionResult.Success -> lang.msg(
                "admin.auction.extend.success",
                "id" to result.auction.id,
                "stall" to result.auction.stallId,
                "end_at" to MarketTime.dateTime(result.auction.endAt)
            )
            is AuctionResult.Failure -> lang.msg("admin.auction.extend.failure", "reason" to result.reason)
            is AuctionResult.NotFound -> lang.msg("admin.auction.extend.not_found")
        }
        sender.sendMessage(component)
    }

    @Subcommand("auction clear")
    @Permission("enthusiamarket.admin")
    fun auctionClear(
        @Context sender: CommandSender,
        @Arg("stall") @Suggests("stallIds") stall: String,
    ) {
        val cleared = auctionService.clearStaleBidData(StallId(stall))
        sender.sendMessage(lang.msg("admin.auction.clear.done", "stall" to stall, "count" to cleared))
    }

    @Subcommand("stall members add")
    @Permission("enthusiamarket.stall.members")
    fun membersAdd(
        @Context sender: Player,
        @Arg("stall") @Suggests("ownerStalls") stall: String,
        @Arg("player") @Suggests("visiblePlayers") player: String,
    ) {
        val target = playerNameResolver.resolve(player)
        if (target == null) {
            sender.sendMessage(lang.msg("stall.members.unknown_player", "player" to player))
            return
        }
        val targetUuid = target.uniqueId
        renderMemberMutation(sender, stall, "added") {
            stallMembers.addMember(StallId(stall), sender.uniqueId, targetUuid) to targetUuid
        }
    }

    @Subcommand("stall members remove")
    @Permission("enthusiamarket.stall.members")
    fun membersRemove(
        @Context sender: Player,
        @Arg("stall") @Suggests("ownerStalls") stall: String,
        @Arg("player") @Suggests("rosterMembers") player: String,
    ) {
        val target = playerNameResolver.resolve(player)
        if (target == null) {
            sender.sendMessage(lang.msg("stall.members.unknown_player", "player" to player))
            return
        }
        val targetUuid = target.uniqueId
        renderMemberMutation(sender, stall, "removed") {
            stallMembers.removeMember(StallId(stall), sender.uniqueId, targetUuid) to targetUuid
        }
    }

    @Subcommand("stall members list")
    @Permission("enthusiamarket.stall.members")
    fun membersList(
        @Context sender: Player,
        @Arg("stall") @Suggests("ownerStalls") stall: String,
    ) {
        when (val r = stallMembers.listMembers(StallId(stall), sender.uniqueId)) {
            is StallMemberService.Result.NotFound ->
                sender.sendMessage(lang.msg("stall.members.not_found", "stall" to stall))
            is StallMemberService.Result.NotAuthorised ->
                sender.sendMessage(lang.msg("stall.members.not_authorised", "stall" to stall))
            is StallMemberService.Result.Rejected ->
                sender.sendMessage(lang.msg("stall.members.rejected", "reason" to r.reason))
            is StallMemberService.Result.Success -> {
                val members = r.stall.members
                if (members.isEmpty()) {
                    sender.sendMessage(lang.msg("stall.members.list_empty", "stall" to stall))
                } else {
                    sender.sendMessage(
                        lang.msg(
                            "stall.members.list_header",
                            "stall" to stall,
                            "count" to members.size,
                        )
                    )
                    for (uuid in members) {
                        val name = org.bukkit.Bukkit.getOfflinePlayer(uuid).name ?: uuid.toString()
                        sender.sendMessage(lang.msg("stall.members.list_entry", "player" to name))
                    }
                }
            }
        }
    }

    private inline fun renderMemberMutation(
        sender: Player,
        stall: String,
        successKey: String,
        op: () -> Pair<StallMemberService.Result, UUID>,
    ) {
        val (result, targetUuid) = op()
        val targetName = org.bukkit.Bukkit.getOfflinePlayer(targetUuid).name ?: targetUuid.toString()
        val msg = when (result) {
            is StallMemberService.Result.Success ->
                lang.msg("stall.members.$successKey", "player" to targetName, "stall" to stall)
            is StallMemberService.Result.NotFound ->
                lang.msg("stall.members.not_found", "stall" to stall)
            is StallMemberService.Result.NotAuthorised ->
                lang.msg("stall.members.not_authorised", "stall" to stall)
            is StallMemberService.Result.Rejected ->
                lang.msg("stall.members.rejected", "reason" to result.reason)
        }
        sender.sendMessage(msg)
    }

    // ----- Sell offers (REQ-260..264) -----

    @Subcommand("stall offer")
    @Permission("enthusiamarket.stall.offer")
    fun stallOffer(
        @Context sender: Player,
        @Arg("stall") @Suggests("ownerStalls") stall: String,
        @Arg("price") @Suggests("goldExamples") price: Long,
    ) {
        val msg = when (val r = sellOffers.create(StallId(stall), sender.uniqueId, price)) {
            is SellOfferService.Result.Created ->
                lang.msg("offer.created", "stall" to stall, "price" to r.offer.price)
            is SellOfferService.Result.NotFound ->
                lang.msg("offer.stall_not_found", "stall" to stall)
            is SellOfferService.Result.NotAuthorised ->
                lang.msg("offer.not_authorised", "stall" to stall)
            is SellOfferService.Result.AuctionOpen ->
                lang.msg("offer.auction_open", "stall" to stall)
            is SellOfferService.Result.OfferOpen ->
                lang.msg("offer.rejected", "reason" to "offer already exists")
            is SellOfferService.Result.Rejected ->
                lang.msg("offer.rejected", "reason" to r.reason)
            is SellOfferService.Result.Cancelled,
            is SellOfferService.Result.Purchased ->
                lang.msg("offer.rejected", "reason" to "unexpected")
        }
        sender.sendMessage(msg)
    }

    @Subcommand("stall offer cancel")
    @Permission("enthusiamarket.stall.offer")
    fun stallOfferCancel(
        @Context sender: Player,
        @Arg("stall") @Suggests("cancelOffers") stall: String,
    ) {
        val msg = when (val r = sellOffers.cancel(StallId(stall), sender.uniqueId)) {
            is SellOfferService.Result.Cancelled ->
                lang.msg("offer.cancelled", "stall" to stall)
            is SellOfferService.Result.NotFound ->
                lang.msg("offer.not_found", "stall" to stall)
            is SellOfferService.Result.NotAuthorised ->
                lang.msg("offer.not_authorised", "stall" to stall)
            is SellOfferService.Result.AuctionOpen,
            is SellOfferService.Result.OfferOpen,
            is SellOfferService.Result.Created,
            is SellOfferService.Result.Purchased,
            is SellOfferService.Result.Rejected ->
                lang.msg("offer.rejected", "reason" to "unexpected")
        }
        sender.sendMessage(msg)
    }

    @Subcommand("stall buy")
    @Permission("enthusiamarket.stall.buy")
    fun stallBuy(
        @Context sender: Player,
        @Arg("stall") @Suggests("buyOffers") stall: String,
    ) {
        val msg = when (val r = sellOffers.purchase(StallId(stall), sender.uniqueId)) {
            is SellOfferService.Result.Purchased -> {
                val total = r.offer.price + r.tax
                lang.msg(
                    "offer.purchased",
                    "stall" to stall,
                    "price" to r.offer.price,
                    "tax" to r.tax,
                    "total" to total,
                )
            }
            is SellOfferService.Result.NotFound ->
                lang.msg("offer.not_found", "stall" to stall)
            is SellOfferService.Result.NotAuthorised ->
                lang.msg("offer.not_authorised", "stall" to stall)
            is SellOfferService.Result.Rejected ->
                lang.msg("offer.rejected", "reason" to r.reason)
            is SellOfferService.Result.AuctionOpen,
            is SellOfferService.Result.OfferOpen,
            is SellOfferService.Result.Created,
            is SellOfferService.Result.Cancelled ->
                lang.msg("offer.rejected", "reason" to "unexpected")
        }
        sender.sendMessage(msg)
    }

    // ----- Change stall ownership in place -----

    @Subcommand("stall convert")
    @Permission("enthusiamarket.stall.convert")
    fun previewStallConversion(
        @Context sender: Player,
        @Arg("stall") @Suggests("ownerStalls") stall: String,
    ) {
        val result = stallConversion?.preview(StallId(stall), sender.uniqueId)
            ?: StallConversionService.Result.Rejected("Stall conversion is unavailable.")
        reportConversion(sender, result)
    }

    @Subcommand("stall convert confirm")
    @Permission("enthusiamarket.stall.convert")
    fun confirmStallConversion(
        @Context sender: Player,
        @Arg("stall") @Suggests("ownerStalls") stall: String,
    ) {
        val result = stallConversion?.confirm(
            StallId(stall), sender.uniqueId, sender.address?.address?.hostAddress ?: "unknown",
        ) ?: StallConversionService.Result.Rejected("Stall conversion is unavailable.")
        reportConversion(sender, result)
    }

    private fun reportConversion(sender: Player, result: StallConversionService.Result) {
        when (result) {
            is StallConversionService.Result.Ready -> {
                val plan = result.plan
                val command = "/em stall convert confirm ${plan.stall.id.value}"
                sender.sendMessage(lang.msg("conversion.quote",
                    "stall" to plan.stall.id.value, "owner" to conversionOwner(sender, plan)))
                sender.sendMessage(lang.msg("conversion.confirm",
                    "seconds" to StallConversionService.CONFIRM_SECONDS, "command" to command)
                    .clickEvent(ClickEvent.suggestCommand(command)))
            }
            is StallConversionService.Result.Converted -> {
                val plan = result.plan
                runCatching {
                    Bukkit.getPluginManager().callEvent(net.badgersmc.em.events.StallStateChangedEvent(
                        plan.stall.id.value, StallState.OWNED, StallState.OWNED,
                    ))
                }.onFailure { plugin.logger.log(Level.WARNING, "Stall conversion sign refresh failed", it) }
                sender.sendMessage(lang.msg("conversion.done",
                    "stall" to plan.stall.id.value, "owner" to conversionOwner(sender, plan)))
            }
            is StallConversionService.Result.Rejected ->
                sender.sendMessage(lang.msg("conversion.rejected", "reason" to result.reason))
        }
    }

    private fun conversionOwner(sender: Player, plan: StallConversionService.Plan): String =
        if (plan.target.type == OwnerType.GUILD) plan.guildName else sender.name

    // ----- Sellback (voluntary relinquish + refund) -----

    @Subcommand("sellback")
    @Permission("enthusiamarket.stall.sellback")
    fun sellback(
        @Context sender: Player,
        @Arg("stall") @Suggests("ownerStalls") stall: String,
    ) {
        prunePendingSellbacks()
        when (val r = sellback.quote(StallId(stall), sender.uniqueId)) {
            is StallSellbackService.QuoteResult.NotFound ->
                sender.sendMessage(lang.msg("sellback.stall_not_found", "stall" to stall))
            is StallSellbackService.QuoteResult.NotOwned ->
                sender.sendMessage(lang.msg("sellback.not_owned", "stall" to stall))
            is StallSellbackService.QuoteResult.NotAuthorised ->
                sender.sendMessage(lang.msg("sellback.not_authorised", "stall" to stall))
            is StallSellbackService.QuoteResult.Ok -> {
                pendingSellbacks[sender.uniqueId to stall] = java.time.Instant.now()
                sender.sendMessage(lang.msg(
                    "sellback.warn.header",
                    "stall" to stall,
                    "refund" to r.quote.refund,
                    "periods" to r.quote.refundedPeriods,
                    "shops" to r.quote.shopCount,
                    "seconds" to sellbackConfirmWindow.seconds,
                ))
                if (r.quote.refundsOriginalPayers) sender.sendMessage(lang.msg("sellback.warn.original_payers"))
                sender.sendMessage(lang.msg("sellback.warn.wipe", "shops" to r.quote.shopCount))
                sender.sendMessage(lang.msg("sellback.warn.remove_belongings"))
                sender.sendMessage(lang.msg("sellback.warn.confirm", "stall" to stall))
            }
        }
    }

    @Subcommand("sellback confirm")
    @Permission("enthusiamarket.stall.sellback")
    fun sellbackConfirm(
        @Context sender: Player,
        @Arg("stall") @Suggests("ownerStalls") stall: String,
    ) {
        val key = sender.uniqueId to stall
        val stagedAt = pendingSellbacks[key]
        if (stagedAt == null ||
            java.time.Duration.between(stagedAt, java.time.Instant.now()) > sellbackConfirmWindow
        ) {
            pendingSellbacks.remove(key)
            sender.sendMessage(lang.msg("sellback.no_pending", "stall" to stall))
            return
        }
        pendingSellbacks.remove(key)

        val msg = when (val r = sellback.execute(StallId(stall), sender.uniqueId)) {
            is StallSellbackService.ExecuteResult.Sold -> lang.msg(
                if (r.refundQueued) "sellback.refund_queued" else "sellback.success",
                "stall" to stall,
                "refund" to r.refund,
                "shops" to r.shopsWiped,
            )
            is StallSellbackService.ExecuteResult.NotFound ->
                lang.msg("sellback.stall_not_found", "stall" to stall)
            is StallSellbackService.ExecuteResult.NotOwned ->
                lang.msg("sellback.not_owned", "stall" to stall)
            is StallSellbackService.ExecuteResult.NotAuthorised ->
                lang.msg("sellback.not_authorised", "stall" to stall)
            is StallSellbackService.ExecuteResult.Rejected ->
                lang.msg("sellback.rejected", "reason" to r.reason)
        }
        sender.sendMessage(msg)
    }

    // ----- WG resync (operator backfill) -----

    @Subcommand("rg resync")
    @Permission("enthusiamarket.admin")
    @Suppress("NestedBlockDepth")
    fun rgResync(@Context sender: CommandSender) {
        var fixed = 0
        var skipped = 0
        var errors = 0
        val access = net.badgersmc.em.application.StallRegionAccessService(guildProvider, regionMembers, mutationGate)
        for (stall in stalls.all()) {
            try {
                if (access.sync(stall)) {
                    regionProvisioner.provision(stall.world, stall.regionId, config.market.stallPriority)
                    fixed++
                } else {
                    skipped++
                }
            } catch (_: Exception) {
                errors++
            }
        }
        sender.sendMessage(lang.msg(
            "admin.rg_resync.result",
            "fixed" to fixed, "skipped" to skipped, "errors" to errors,
        ))
    }

    @Subcommand("stall setkind")
    @Permission("enthusiamarket.stall.setkind")
    fun stallSetKind(@Context sender: CommandSender, @Arg("stall") @Suggests("stallIds") stallId: String, @Arg("kind") @Suggests("stallKinds") kind: String) {
        val ok = applySetKind(stalls, stallId, kind)
        sender.sendMessage(
            if (ok) lang.msg("stall.setkind.ok", "stall" to stallId, "kind" to kind)
            else lang.msg("stall.setkind.missing", "stall" to stallId)
        )
    }

    @Subcommand("stall entitylimit set")
    @Permission("enthusiamarket.stall.entitylimit")
    fun stallEntityLimit(@Context sender: CommandSender, @Arg("stall") @Suggests("stallIds") stallId: String, @Arg("type") @Suggests("entityTypes") type: String, @Arg("extra") @Suggests("extraCounts") extra: Int) {
        val ok = applyEntityLimit(stalls, stallId, type, extra)
        sender.sendMessage(
            if (ok) lang.msg("stall.entitylimit.ok", "stall" to stallId, "type" to type, "extra" to extra)
            else lang.msg("stall.entitylimit.missing", "stall" to stallId)
        )
    }

    @Subcommand("stall recount")
    @Permission("enthusiamarket.stall.recount")
    fun stallRecount(@Context sender: CommandSender, @Arg("stall") @Suggests("stallIds") stallId: String) {
        val stall = stalls.findById(StallId(stallId))
        if (stall == null) {
            sender.sendMessage(lang.msg("stall.recount.missing", "stall" to stallId))
            return
        }
        val counts = entityCounts(stall)
        entityCounter.recount(stallId, counts)
        sender.sendMessage(lang.msg("stall.recount.ok", "stall" to stallId, "total" to counts.values.sum()))
    }

    private fun entityCounts(stall: net.badgersmc.em.domain.stall.Stall): Map<String, Int> {
        val world = org.bukkit.Bukkit.getWorld(stall.world)
        val bounds = regionProvider.bounds(stall.world, stall.regionId)
        val counts = HashMap<String, Int>()
        if (world != null && bounds != null) {
            // Bounded scan over the region's cuboid (not the whole world) — a
            // stall region is a cuboid, so its bounding box equals the region.
            val box = org.bukkit.util.BoundingBox(
                bounds.minX.toDouble(), bounds.minY.toDouble(), bounds.minZ.toDouble(),
                (bounds.maxX + 1).toDouble(), (bounds.maxY + 1).toDouble(), (bounds.maxZ + 1).toDouble(),
            )
            for (entity in world.getNearbyEntities(box)) {
                val t = entity.type.name.lowercase(java.util.Locale.ROOT)
                counts[t] = (counts[t] ?: 0) + 1
            }
        }
        return counts
    }

    @Subcommand("stall info")
    @Permission("enthusiamarket.stall.info")
    fun stallInfo(@Context sender: CommandSender, @Arg("stall") @Suggests("stallIds") stallId: String) {
        val info = stallInfo.infoFor(StallId(stallId))
        if (info == null) {
            sender.sendMessage(lang.msg("stall.info.missing", "stall" to stallId))
            return
        }
        sender.sendMessage(renderInfoCard(info))
    }

    private fun renderInfoCard(info: net.badgersmc.em.application.StallInfo) = lang.msg(
        "stall.info.card",
        "stall" to info.stallId,
        "kind" to info.kind,
        "state" to info.state.name,
        "owner" to info.ownerName,
        "members" to info.memberCount,
        "rent" to info.currentRent,
        "next" to (info.nextRentAt?.let(MarketTime::dateTime) ?: "—"),
        "width" to info.width,
        "height" to info.height,
        "length" to info.length,
        "available" to if (info.available) "yes" else "no",
    )

    @Subcommand("stall outline")
    @Permission("enthusiamarket.stall.outline")
    fun stallOutline(@Context sender: CommandSender, @Arg("stall") @Suggests("stallIds") stallId: String, @Arg("seconds") @Suggests("outlineSeconds") seconds: Int) {
        val player = sender as? Player ?: run {
            sender.sendMessage(lang.msg("stall.outline.player_only"))
            return
        }
        outline(player, stallId, seconds)
    }

    private fun outline(sender: Player, stallId: String, seconds: Int) {
        val stall = stalls.findById(StallId(stallId))
        if (stall == null) {
            sender.sendMessage(lang.msg("stall.outline.missing", "stall" to stallId))
            return
        }
        val bounds = regionProvider.bounds(stall.world, stall.regionId)
        if (bounds == null) {
            sender.sendMessage(lang.msg("stall.outline.no_region", "stall" to stallId))
            return
        }
        val dur = if (seconds <= 0) 10 else seconds
        particleBorders.addOutline(
            sender.uniqueId, stallId, stall.world, bounds,
            java.time.Instant.now().plusSeconds(dur.toLong())
        )
        sender.sendMessage(lang.msg("stall.outline.ok", "stall" to stallId, "seconds" to dur))
    }

    @Subcommand("region edit")
    @Permission("enthusiamarket.admin.region")
    fun regionEdit(@Context sender: CommandSender, @Arg("stallId") @Suggests("stallRegionIds") stallId: String) {
        val player = sender as? Player ?: run { sender.sendMessage(lang.msg("stall_region.player_only")); return }
        val editor = regionEditor ?: run { sender.sendMessage(lang.msg("stall_region.unavailable")); return }
        sender.sendMessage(lang.msg(editor.begin(player, stallId)))
    }

    @Subcommand("region editfloor")
    @Permission("enthusiamarket.admin.region")
    fun regionEditFloor(@Context sender: CommandSender, @Arg("stallId") @Suggests("stallRegionIds") stallId: String) =
        regionCommand(sender) { it.begin(sender as Player, stallId, floorOnly = true) }

    @Subcommand("region delete")
    @Permission("enthusiamarket.admin.region")
    fun regionDelete(@Context sender: CommandSender, @Arg("stallId") @Suggests("stallRegionIds") stallId: String) {
        val editor = regionEditor ?: run { sender.sendMessage(lang.msg("stall_region.unavailable")); return }
        sender.sendMessage(lang.msg(editor.delete(stallId)))
    }

    @Subcommand("region audit")
    @Permission("enthusiamarket.admin.region")
    fun regionAudit(@Context sender: CommandSender) {
        val editor = regionEditor ?: run { sender.sendMessage(lang.msg("stall_region.unavailable")); return }
        val (error, report) = editor.auditOverlaps()
        if (error.isNotEmpty()) {
            sender.sendMessage(lang.msg(error))
            return
        }
        val result = requireNotNull(report)
        sender.sendMessage(lang.msg(
            if (result.overlaps.isEmpty() && result.unverified.isEmpty()) "stall_region.audit_clear" else "stall_region.audit_summary",
            "overlaps" to result.overlaps.size,
            "unverified" to result.unverified.size,
        ))
        result.overlaps.take(MAX_REGION_AUDIT_LINES).forEach { (first, second) ->
            sender.sendMessage(lang.msg("stall_region.audit_overlap", "first" to first, "second" to second))
        }
        result.unverified.take(MAX_REGION_AUDIT_LINES).forEach { (first, second) ->
            sender.sendMessage(lang.msg("stall_region.audit_unverified", "first" to first, "second" to second))
        }
        val omitted = (result.overlaps.size - MAX_REGION_AUDIT_LINES).coerceAtLeast(0) +
            (result.unverified.size - MAX_REGION_AUDIT_LINES).coerceAtLeast(0)
        if (omitted > 0) sender.sendMessage(lang.msg("stall_region.audit_omitted", "count" to omitted))
    }

    @Subcommand("region height")
    @Permission("enthusiamarket.admin.region")
    fun regionHeight(@Context sender: CommandSender, @Arg("topY") topY: Int) {
        val player = sender as? Player ?: run { sender.sendMessage(lang.msg("stall_region.player_only")); return }
        val editor = regionEditor ?: run { sender.sendMessage(lang.msg("stall_region.unavailable")); return }
        sender.sendMessage(lang.msg(editor.setTop(player, topY)))
    }

    @Subcommand("region undo")
    @Permission("enthusiamarket.admin.region")
    fun regionUndo(@Context sender: CommandSender) = regionCommand(sender) { it.undo(sender as Player) }

    @Subcommand("region addfloor")
    @Permission("enthusiamarket.admin.region")
    fun regionAddFloor(@Context sender: CommandSender) = regionCommand(sender) { it.addFloor(sender as Player) }

    @Subcommand("region removefloor")
    @Permission("enthusiamarket.admin.region")
    fun regionRemoveFloor(@Context sender: CommandSender) = regionCommand(sender) { it.removeFloor(sender as Player) }

    @Subcommand("region preview")
    @Permission("enthusiamarket.admin.region")
    fun regionPreview(@Context sender: CommandSender) {
        val player = sender as? Player ?: run { sender.sendMessage(lang.msg("stall_region.player_only")); return }
        val editor = regionEditor ?: run { sender.sendMessage(lang.msg("stall_region.unavailable")); return }
        val result = editor.preview(player)
        sender.sendMessage(lang.msg(result))
        if (result == "stall_region.previewed") {
            val trimmed = editor.overlapTrimmedBlocks(player)
            if (trimmed > 0) sender.sendMessage(lang.msg("stall_region.overlap_trimmed", "count" to trimmed))
        }
    }

    @Subcommand("region confirm")
    @Permission("enthusiamarket.admin.region")
    fun regionConfirm(@Context sender: CommandSender) = regionCommand(sender) { it.confirm(sender as Player) }

    @Subcommand("region cancel")
    @Permission("enthusiamarket.admin.region")
    fun regionCancel(@Context sender: CommandSender) = regionCommand(sender) { it.cancel(sender as Player) }

    private fun regionCommand(sender: CommandSender, action: (net.badgersmc.em.infrastructure.listeners.StallRegionEditor) -> String) {
        val player = sender as? Player ?: run { sender.sendMessage(lang.msg("stall_region.player_only")); return }
        val editor = regionEditor ?: run { sender.sendMessage(lang.msg("stall_region.unavailable")); return }
        sender.sendMessage(lang.msg(action(editor)))
    }

    fun stallRegionIds(): List<String> = (regionProvider.listByPrefix(config.market.world, config.market.regionPrefix).map { it.id } +
        stalls.all().map { it.id.value }).distinct().sorted()

    // ----- Guild trade policy -----

    @Subcommand("guild policy")
    @Permission("enthusiamarket.guild.policy")
    fun guildPolicy(@Context sender: CommandSender) {
        val player = sender as? Player ?: run { sender.sendMessage(lang.msg("command.players_only")); return }
        val scope = stalls.all().firstOrNull {
            it.owner.type == OwnerType.SOLO && it.owner.id == player.uniqueId.toString() &&
                it.state in listOf(StallState.OWNED, StallState.GRACE)
        }?.tradePolicyScope()
        if (scope == null) {
            guildWidePolicy(sender)
        } else {
            GuildTradePolicyMenu(player.uniqueId, scope, policyService, guildProvider, lang).open(player)
        }
    }

    @Subcommand("guild policy guild")
    @Permission("enthusiamarket.guild.policy")
    fun guildWidePolicy(@Context sender: CommandSender) {
        val player = sender as? Player ?: run { sender.sendMessage(lang.msg("command.players_only")); return }
        val guild = guildProvider.guildOf(player.uniqueId) ?: run { player.sendMessage(lang.msg("guildpolicy.not_in_guild")); return }
        if (!guildProvider.hasShopPermission(player.uniqueId, guild.id, GuildProvider.GuildPermission.MANAGE_SHOPS)) {
            player.sendMessage(lang.msg("guildpolicy.no_permission")); return
        }
        GuildTradePolicyMenu(player.uniqueId, guild.id, policyService, guildProvider, lang).open(player)
    }

    // ----- Maintenance freeze (server-closure maintenance window) -----

    /** Pause all rent/auction timers before the server closes for maintenance. */
    @Subcommand("maintenance freeze")
    @Permission("enthusiamarket.admin.maintenance")
    fun maintenanceFreeze(@Context sender: CommandSender) = MaintenanceCommandMessages(lang, maintenanceFreeze).freeze(sender)

    /** Lift the freeze and shift every timer forward by the frozen duration. */
    @Subcommand("maintenance unfreeze")
    @Permission("enthusiamarket.admin.maintenance")
    fun maintenanceUnfreeze(@Context sender: CommandSender) = MaintenanceCommandMessages(lang, maintenanceFreeze).unfreeze(sender)

    /** Show whether a maintenance freeze is active. */
    @Subcommand("maintenance status")
    @Permission("enthusiamarket.admin.maintenance")
    fun maintenanceStatus(@Context sender: CommandSender) = MaintenanceCommandMessages(lang, maintenanceFreeze).status(sender)

    // ----- Admin evict (force unclaim) -----

    @Subcommand("evict")
    @Permission("enthusiamarket.admin.evict")
    fun evict(
        @Context sender: CommandSender,
        @Arg("stall") @Suggests("stallIds") stall: String,
    ) {
        val msg = when (stallEviction.evict(StallId(stall))) {
            is StallEvictionService.Result.Evicted ->
                lang.msg("admin.evict.success", "stall" to stall)
            is StallEvictionService.Result.NotFound ->
                lang.msg("admin.evict.not_found", "stall" to stall)
            is StallEvictionService.Result.NotOwned ->
                lang.msg("admin.evict.not_owned", "stall" to stall)
            is StallEvictionService.Result.Blocked ->
                lang.msg("admin.evict.blocked", "stall" to stall)
        }
        sender.sendMessage(msg)
    }

    @Subcommand("help")
    fun help(
        @Context sender: CommandSender,
    ) {
        val menu = net.badgersmc.em.interaction.help.HelpTopicsRenderer.renderTopicMenu()
        sender.sendMessage(menu)
    }

    @Subcommand("help topic")
    fun helpTopic(
        @Context sender: CommandSender,
        @Arg("topic") topicSlug: String,
    ) {
        val topic = net.badgersmc.em.interaction.help.HelpTopics.bySlug(topicSlug)
        if (topic == null) {
            sender.sendMessage(lang.msg("shop.help.unknown_topic", "topic" to topicSlug))
            return
        }
        sender.sendMessage(net.badgersmc.em.interaction.help.HelpTopicsRenderer.renderTopicPage(topic))
    }

    /** Re-render all shop signs from the database. */
    @Subcommand("refreshsigns")
    @Permission("enthusiamarket.admin.shop")
    fun refreshSigns(@Context sender: CommandSender) {
        val player = sender as? Player ?: run { sender.sendMessage(lang.msg("shop.cmd.players_only")); return }
        val shops = shopRepository.all()
        var fixed = 0; var skipped = 0; var errors = 0
        for (shop in shops) {
            try {
                val world = org.bukkit.Bukkit.getWorld(shop.signWorld)
                if (world == null) { errors++; continue }
                val sign = world.getBlockAt(shop.signX, shop.signY, shop.signZ).state as? org.bukkit.block.Sign
                if (sign == null) { skipped++; continue }
                SignRenderHelper.renderToSign(signRenderer, sign, shop)
                fixed++
            } catch (_: Exception) {
                errors++
            }
        }
        player.sendMessage(lang.msg("admin.refreshsigns.result", "fixed" to fixed, "skipped" to skipped, "errors" to errors))
    }

    @Subcommand("websync status")
    @Permission(WEBSYNC_PERMISSION)
    fun webSyncStatus(@Context sender: CommandSender) = websiteCommands.webSyncStatus(sender)

    @Subcommand("websync secret")
    @Permission(WEBSYNC_PERMISSION)
    fun webSyncSecret(@Context sender: CommandSender, @Arg("value") value: WebsiteSyncSecretArgument) = websiteCommands.webSyncSecret(sender, value)

    @Subcommand("websync clear-secret")
    @Permission(WEBSYNC_PERMISSION)
    fun webSyncClearSecret(@Context sender: CommandSender, @Arg("confirmation") confirmation: String) = websiteCommands.webSyncClearSecret(sender, confirmation)

    @Subcommand("websync test")
    @Permission(WEBSYNC_PERMISSION)
    fun webSyncTest(@Context sender: CommandSender) = websiteCommands.webSyncTest(sender)

    @Subcommand("websync validate")
    @Permission(WEBSYNC_PERMISSION)
    fun webSyncValidate(@Context sender: CommandSender) = websiteCommands.webSyncValidate(sender)

    @Subcommand("websync full")
    @Permission(WEBSYNC_PERMISSION)
    fun webSyncFull(@Context sender: CommandSender) = websiteCommands.webSyncFull(sender)

    @Subcommand("websync enable")
    @Permission(WEBSYNC_PERMISSION)
    fun webSyncEnable(@Context sender: CommandSender) = websiteCommands.webSyncEnable(sender)

    @Subcommand("websync disable")
    @Permission(WEBSYNC_PERMISSION)
    fun webSyncDisable(@Context sender: CommandSender) = websiteCommands.webSyncDisable(sender)

    @Subcommand("websync retry")
    @Permission(WEBSYNC_PERMISSION)
    fun webSyncRetry(@Context sender: CommandSender) = websiteCommands.webSyncRetry(sender)

    private val websiteCommands = WebsiteSyncCommands(websiteSync)

    /**
     * Drop expired entries from [pendingSellbacks] so the map doesn't
     * leak across stagings that never confirm. Called inline on every
     * sellback subcommand — keeps the cost O(n) on small n with no
     * background scheduler.
     */
    private fun prunePendingSellbacks() {
        val now = java.time.Instant.now()
        pendingSellbacks.entries.removeIf {
            java.time.Duration.between(it.value, now) > sellbackConfirmWindow
        }
    }


    internal companion object {
        internal const val LIST_PAGE_SIZE = 6
        private const val MAX_REGION_AUDIT_LINES = 25
        private val BULK_RENT_DURATION = Regex("^([1-9][0-9]*)([mhd])$")

        const val KEY_WORLD = "world"
        const val KEY_REGION_PREFIX = "region_prefix"
        const val WEBSYNC_PERMISSION = "enthusiamarket.admin.websync"


        /** Set a stall's region kind. Returns false when the stall is missing. */
        fun applySetKind(repo: StallRepository, stallId: String, kind: String): Boolean {
            val stall = repo.findById(StallId(stallId)) ?: return false
            repo.save(stall.copy(kind = kind))
            return true
        }

        /** Set a per-stall per-type entity-limit override. Returns false when missing. */
        fun applyEntityLimit(repo: StallRepository, stallId: String, type: String, extra: Int): Boolean {
            val stall = repo.findById(StallId(stallId)) ?: return false
            val merged = stall.extraEntities.toMutableMap()
            merged[type.lowercase()] = extra
            repo.save(stall.copy(extraEntities = merged))
            return true
        }
    }
}
