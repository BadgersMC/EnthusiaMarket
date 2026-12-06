package net.badgersmc.em.infrastructure.website

import java.io.File
import java.net.URI
import java.time.Instant
import javax.sql.DataSource
import net.badgersmc.em.config.EnthusiaMarketConfig
import net.badgersmc.em.infrastructure.persistence.WebsiteSalesArchiveSql
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.plugin.java.JavaPlugin

internal class WebsiteSalesBootstrap(private val plugin: JavaPlugin, private val historyDrained: () -> Boolean) {
    fun start(ds: DataSource, config: EnthusiaMarketConfig): AutoCloseable? {
        try {
            val file = File(plugin.dataFolder, "website-sales.yml")
            if (!file.exists()) plugin.saveResource("website-sales.yml", false)
            val settings = YamlConfiguration.loadConfiguration(file)
            if (!settings.getBoolean("enabled", false)) return null
            require(salesCurrencyVerified())
            val destination = settings.getString("push-url").orEmpty()
            if (destination.isNotBlank()) return startPush(ds, config, settings, URI.create(destination))
            val server = websiteServer(ds, config, settings)
            try { server.start(); return server } catch (failure: Exception) { server.close(); throw failure }
        } catch (_: Exception) { plugin.logger.warning("Website sales feed disabled: invalid configuration or unavailable listener"); return null }
    }

    private fun websiteServer(ds: DataSource, config: EnthusiaMarketConfig, settings: YamlConfiguration): WebsiteSalesHttpServer {
        val generation = salesGeneration(settings)
        val configuredGeneration = generation.read() // Fail closed if control state is unavailable.
        val archive = WebsiteSalesArchiveSql(ds)
        val port = settings.getInt("port", 8124)
        require(port in 1..65535)
        return WebsiteSalesHttpServer(
            port, websiteToken(settings),
            generation::read,
            settings.getString("bind-address", "127.0.0.1") ?: "127.0.0.1",
            reader = archive,
            coverage = {
                coverageWindow(config, settings, archive) {
                    settings.getString("award-generation") == configuredGeneration.toString() &&
                        generation.read() == configuredGeneration
                }
            },
        )
    }

    private fun startPush(ds: DataSource, config: EnthusiaMarketConfig, settings: YamlConfiguration, uri: URI): WebsiteSalesPush {
        require(config.shop.archiveCaptureEnabled) { "Sales archive capture must be enabled for push" }
        val generation = salesGeneration(settings)
        val configuredGeneration = generation.read()
        val archive = WebsiteSalesArchiveSql(ds)
        val pages = WebsiteSalesPages(generation::read, archive) {
            coverageWindow(config, settings, archive) {
                settings.getString("award-generation") == configuredGeneration.toString() &&
                    generation.read() == configuredGeneration
            }
        }
        val name = settings.getString("push-secret-file").orEmpty()
        require(name.matches(Regex("[A-Za-z0-9_.-]+")) && name !in setOf(".", ".."))
        val secret = File(plugin.dataFolder, name).inputStream().use { it.readNBytes(8193) }
        require(secret.size <= 8192)
        val publisher = WebsiteSalesPush(uri, secret.toString(Charsets.UTF_8).trim(), generation::read, pages)
        try {
            publisher.start(plugin.logger)
            return publisher
        } catch (failure: Exception) {
            publisher.close()
            throw failure
        }
    }

    private fun websiteToken(settings: YamlConfiguration): String {
        return System.getenv("ENTHUSIA_MARKET_SALES_TOKEN")
            ?: settings.getString("token-file")?.takeIf(String::isNotBlank)?.let { File(plugin.dataFolder, it).readText().trim() }
            ?: ""
    }

    private fun salesGeneration(settings: YamlConfiguration): SalesGenerationFile {
        val generationPath = (System.getenv("ENTHUSIA_MARKET_SALES_GENERATION_FILE")
            ?: settings.getString("generation-file"))
            ?.takeIf { it.isNotBlank() } ?: error("Missing sales generation control file")
        return SalesGenerationFile(java.nio.file.Path.of(generationPath))
    }

    private fun coverageWindow(
        config: EnthusiaMarketConfig,
        settings: YamlConfiguration,
        archive: WebsiteSalesArchiveSql,
        generationMatches: () -> Boolean,
    ): Pair<Instant, Instant>? {
        val through = Instant.now()
        if (!config.shop.archiveCaptureEnabled) return null
        val start = coverageStart(settings, through) ?: return null
        if (!generationMatches()) return null
        return (start to through).takeIf { captureComplete(archive, start) }
    }

    private fun captureComplete(archive: WebsiteSalesArchiveSql, start: Instant) =
        historyDrained() && !archive.hasRejectionsSince(start.toEpochMilli())

    private fun coverageStart(settings: YamlConfiguration, through: Instant): Instant? =
        settings.getString("award-capture-from")?.takeIf { it.isNotBlank() }?.let(Instant::parse)?.takeIf { it < through }
}
