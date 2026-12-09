package net.badgersmc.em.infrastructure.commands

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.arguments.ArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder.literal
import com.mojang.brigadier.builder.RequiredArgumentBuilder.argument
import net.badgersmc.nexus.paper.commands.PaperCommandScanner
import net.badgersmc.nexus.paper.commands.arguments.PaperArgumentResolvers
import kotlin.test.Test
import kotlin.test.assertEquals

class GuildBidCommandRegistrationTest {
    @Test fun `bidguild accepts quoted names and legacy UUIDs with an optional guild argument`() {
        GuildBidArgumentRegistration.register()
        MarketSearchArgumentRegistration.register()
        WebsiteSyncSecretArgumentRegistration.register()
        val bid = PaperCommandScanner().scanCommands("net.badgersmc.em.infrastructure.commands", javaClass.classLoader)
            .single { it.annotation.name == "em" }.subcommands.single { it.path == listOf("bidguild") }
        val guild = bid.parameters.single { it.isArg && it.name == "guild" }
        kotlin.test.assertTrue(AdminCommands::bidGuild.parameters.last().isOptional)
        val resolver = requireNotNull(PaperArgumentResolvers.get(guild.type))
        @Suppress("UNCHECKED_CAST")
        val type = resolver.argumentType() as ArgumentType<Any>
        var selected: String? = null
        val dispatcher = CommandDispatcher<Unit>()
        dispatcher.register(literal<Unit>("bidguild").executes { selected = null; 1 }.then(
            argument<Unit, Any>(guild.name, type).executes {
                selected = (resolver.extract(it, guild.name) as GuildBidArgument).value
                1
            }
        ))
        val id = "00000000-0000-4000-8000-000000000001"
        val inputs = mapOf("IceBreakers" to "IceBreakers", "\"The Forge\"" to "The Forge", id to id)
        for ((input, name) in inputs) {
            dispatcher.execute("bidguild $input", Unit)
            assertEquals(name, selected)
        }
        dispatcher.execute("bidguild", Unit)
        assertEquals(null, selected)
    }
}
