package net.badgersmc.em.infrastructure.commands

import com.mojang.brigadier.arguments.ArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.context.CommandContext
import net.badgersmc.nexus.paper.commands.arguments.PaperArgumentResolver
import net.badgersmc.nexus.paper.commands.arguments.PaperArgumentResolvers

data class GuildBidArgument(val value: String)

internal object GuildBidArgumentRegistration {
    fun register() {
        PaperArgumentResolvers.register(object : PaperArgumentResolver<GuildBidArgument> {
            override val type = GuildBidArgument::class

            @Suppress("UNCHECKED_CAST")
            override fun argumentType(): ArgumentType<GuildBidArgument> =
                StringArgumentType.string() as ArgumentType<GuildBidArgument>

            override fun extract(context: CommandContext<*>, name: String): GuildBidArgument =
                GuildBidArgument(StringArgumentType.getString(context, name))
        })
    }
}
