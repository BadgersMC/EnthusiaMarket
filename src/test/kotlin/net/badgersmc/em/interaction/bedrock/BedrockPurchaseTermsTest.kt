package net.badgersmc.em.interaction.bedrock

import io.mockk.every
import io.mockk.mockkObject
import io.mockk.unmockkObject
import net.badgersmc.em.application.ItemStackSerializer
import net.badgersmc.em.domain.shop.Shop
import net.badgersmc.em.domain.shop.SignDirection
import net.badgersmc.em.infrastructure.i18n.EnthusiaMarketLang
import net.badgersmc.nexus.i18n.LangHost
import net.badgersmc.nexus.i18n.LangService
import net.badgersmc.nexus.i18n.Locale
import org.bukkit.ChatColor
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.geysermc.cumulus.form.SimpleForm
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.mockbukkit.mockbukkit.MockBukkit
import java.nio.file.Files
import java.nio.file.Path
import java.util.logging.Logger
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BedrockPurchaseTermsTest {
    @TempDir lateinit var directory: Path
    private lateinit var customer: Player
    private lateinit var owner: Player
    private lateinit var lang: LangService

    @BeforeEach fun start() {
        val server = MockBukkit.mock()
        owner = server.addPlayer("Seller")
        customer = server.addPlayer("Customer")
        mockkObject(ItemStackSerializer)
        every { ItemStackSerializer.deserialize("offer") } returns ItemStack(Material.STONE)
        every { ItemStackSerializer.deserialize("payment") } returns ItemStack(Material.EMERALD)
        val host = object : LangHost {
            override val dataFolder = directory.toFile()
            override val resourceClassLoader = javaClass.classLoader
        }
        lang = LangService(host, Locale("en_US"), EnthusiaMarketLang::class.java)
    }

    @AfterEach fun stop() {
        unmockkObject(ItemStackSerializer)
        MockBukkit.unmock()
    }

    @Test fun `buying a bundle states the item received and the total payment`() {
        val terms = content(SignDirection.SELL)
        assertFalse("each" in terms, terms)
        assertLine(terms, "receive", "8", "stone")
        assertLine(terms, "give", "20", "currency")
    }

    @Test fun `selling a bundle reverses payment and item roles`() {
        val terms = content(SignDirection.BUY)
        assertLine(terms, "give", "8", "stone")
        assertLine(terms, "receive", "20", "currency")
    }

    @Test fun `barter identifies the requested item separately from the offered bundle`() {
        val terms = content(SignDirection.TRADE)
        assertLine(terms, "give", "4", "emerald")
        assertLine(terms, "receive", "8", "stone")
        assertFalse("currency" in terms, terms)
    }

    @Test fun `shows the adjusted bundle total and available trades rather than unit price`() {
        val terms = content(SignDirection.SELL, displayedPrice = 23, stockTrades = 3)
        assertLine(terms, "give", "23", "currency")
        assertLine(terms, "stock", "3")
        assertFalse("each" in terms, terms)
    }

    @Test fun `stock distinguishes zero unlimited unloaded and a shop buying from players`() {
        assertLine(content(SignDirection.SELL, stockTrades = 0), "stock", "0")
        val unlimited = content(SignDirection.SELL, stockTrades = Int.MAX_VALUE)
        assertLine(unlimited, "stock", "unlimited")
        assertFalse(Int.MAX_VALUE.toString() in unlimited, unlimited)
        assertLine(content(SignDirection.SELL), "stock", "unavailable")
        assertLine(content(SignDirection.BUY), "stock", "not applicable")
    }

    @Test fun `old locale files do not override the corrected summary or lose title customization`() {
        Files.writeString(directory.resolve("lang/en_US.yml"), """
            bedrock:
              purchase:
                title: 'My market'
                content: 'Old item price each'
        """.trimIndent())
        lang.reload()

        val form = form(SignDirection.SELL)
        val terms = plain(form.content())
        assertLine(terms, "give", "20", "currency")
        assertFalse("old item price each" in terms, terms)
        assertTrue("my market" in plain(form.title()))
    }

    private fun content(direction: SignDirection, displayedPrice: Long? = null, stockTrades: Int? = null): String =
        plain(form(direction, displayedPrice, stockTrades).content())

    private fun form(direction: SignDirection, displayedPrice: Long? = null, stockTrades: Int? = null): SimpleForm {
        val barter = direction == SignDirection.TRADE
        val shop = Shop(1, "s1", owner.uniqueId, "w", 1, 2, 3, "w", 1, 1, 3,
            "offer", 8, if (barter) "payment" else "money", if (barter) 4 else 20,
            direction = direction)
        return BedrockPurchaseForm(customer, shop, { error("Rendering must not trade") },
            Logger.getAnonymousLogger(), lang, displayedPrice ?: shop.costAmount.toLong(), stockTrades).buildForm()
    }

    private fun plain(value: String): String = checkNotNull(ChatColor.stripColor(value)).lowercase()

    private fun assertLine(text: String, vararg tokens: String) {
        assertTrue(text.lineSequence().any { line -> tokens.all { it in line } }, text)
    }
}
