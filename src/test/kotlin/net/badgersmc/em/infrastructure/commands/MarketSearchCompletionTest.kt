package net.badgersmc.em.infrastructure.commands

import com.mojang.brigadier.CommandDispatcher
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.mockbukkit.mockbukkit.MockBukkit
import io.mockk.mockk
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MarketSearchCompletionTest {
    @BeforeEach fun start() { MockBukkit.mock() }
    @AfterEach fun stop() { MockBukkit.unmock() }

    @Test fun `real finditem node routes buy searches and preserves greedy completion`() {
        val dispatcher = CommandDispatcher<CommandSourceStack>()
        val sender = mockk<CommandSourceStack>()
        val player = mockk<org.bukkit.entity.Player>()
        io.mockk.every { sender.sender } returns player
        io.mockk.every { player.hasPermission("enthusiamarket.shop.use") } returns true
        val calls = mutableListOf<String>()
        dispatcher.root.addChild(FindItemRegistrar.command(marketSearchSuggestions(listOf("STONE")),
            mockk(), { calls.add("directory") }) { _, label, _, mode -> calls.add("$mode $label") })
        for (cmd in listOf("finditem", "finditem stone", "finditem buy", "finditem buy item:stone")) {
            assertEquals(1, dispatcher.execute(cmd, sender))
        }
        assertEquals(listOf("directory", "ANY stone", "BUY Buy Orders", "BUY item:stone"), calls)
        val partial = "finditem buy sharpness "
        val choices = dispatcher.getCompletionSuggestions(dispatcher.parse(partial, sender)).join().list
        assertTrue(choices.any { it.apply(partial) == "finditem buy Sharpness V" })
    }

    @Test fun `shared greedy completion replaces the entire search argument including spaces`() {
        val dispatcher = CommandDispatcher<CommandSourceStack>()
        val provider = marketSearchSuggestions(listOf("STONE"))
        fun query() = Commands.argument("query", MarketSearchArgumentRegistration.argumentType())
            .suggests(provider).executes { 1 }
        dispatcher.register(Commands.literal("finditem").then(query()))
        dispatcher.register(Commands.literal("shop").then(Commands.literal("search").then(query())))
        val sender = mockk<CommandSourceStack>()

        for (prefix in listOf("finditem ", "shop search ")) {
            val partial = prefix + "sharpness "
            val choices = dispatcher.getCompletionSuggestions(dispatcher.parse(partial, sender)).join().list
            assertEquals(5, choices.size)
            assertTrue(choices.any { it.apply(partial) == prefix + "Sharpness V" })
            val name = prefix + "mend"
            val suggestion = dispatcher.getCompletionSuggestions(dispatcher.parse(name, sender)).join().list.single()
            assertEquals(prefix + "Mending", suggestion.apply(name))
        }
    }
}
