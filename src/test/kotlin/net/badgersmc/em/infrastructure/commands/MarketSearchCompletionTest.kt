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
