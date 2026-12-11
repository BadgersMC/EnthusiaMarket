package net.badgersmc.em.interaction.gui

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import net.badgersmc.em.application.ItemStackSerializer
import net.badgersmc.em.application.ShopSignRenderer
import net.badgersmc.em.config.EnthusiaMarketConfig
import net.badgersmc.em.interaction.bedrock.BedrockCreateShopForm
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.Sign
import org.bukkit.block.sign.SignSide
import org.bukkit.block.sign.Side
import org.geysermc.cumulus.form.impl.custom.CustomFormDefinition
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertFalse

class ShopCreationSearchDefaultMenusTest : ShopMenuFixture() {
    private val config = EnthusiaMarketConfig()

    @Test fun `Java confirmation uses the current new shop search default`() {
        val (sign, container) = shopLocations()
        CreateShopMenu(
            "stall1", player.uniqueId, sign, container, "diamond", repository, lang,
            searchEnabledByDefault = { config.shop.searchDefault },
        ).open(player)
        config.shop.searchDefault = false
        click(34)
        checkStoredDefault()
    }

    @Test fun `Bedrock form response uses the current new shop search default`() {
        val (sign, container) = shopLocations()
        every { lang.legacy(any(), *anyVararg()) } answers { firstArg() }
        val form = BedrockCreateShopForm(
            player, player.uniqueId, "stall1", sign, container, "diamond", repository,
            Logger.getAnonymousLogger(), lang, ShopSignRenderer(),
            searchEnabledByDefault = { config.shop.searchDefault },
        ).buildForm()
        config.shop.searchDefault = false
        CustomFormDefinition.instance().handleFormResponse(form, """[null, 0, "10", "1"]""")
        checkStoredDefault()
    }

    private fun checkStoredDefault() {
        verify(exactly = 1) { repository.upsert(any()) }
        assertFalse(current.searchEnabled)
    }

    private fun shopLocations(): Pair<Location, Location> {
        every { ItemStackSerializer.serialize(any()) } returns "money"
        val world = mockk<World>()
        val block = mockk<Block>()
        val sign = mockk<Sign>()
        every { world.name } returns "world"
        every { world.getBlockAt(1, 64, 3) } returns block
        every { world.getBlockAt(match<Location> { it.blockX == 1 && it.blockY == 64 && it.blockZ == 3 }) } returns block
        every { block.state } returns sign
        every { sign.getSide(Side.FRONT) } returns mockk<SignSide>(relaxed = true)
        every { sign.update(true, false) } returns true
        return Location(world, 1.0, 64.0, 3.0) to Location(world, 1.0, 64.0, 4.0)
    }
}