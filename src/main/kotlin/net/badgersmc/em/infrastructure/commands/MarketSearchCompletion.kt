package net.badgersmc.em.infrastructure.commands

import com.mojang.brigadier.suggestion.SuggestionProvider
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.registry.RegistryAccess
import io.papermc.paper.registry.RegistryKey
import net.badgersmc.em.application.MarketSearchSuggestions
import org.bukkit.potion.PotionType
import java.util.Locale

internal fun marketSearchSuggestions(itemNames: List<String>): SuggestionProvider<CommandSourceStack> {
    val registry = RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT)
    val enchantments = registry.map { enchantment ->
        val key = registry.getKeyOrThrow(enchantment)
        MarketSearchSuggestions.EnchantmentOption(key.namespace, key.key, enchantment.maxLevel)
    }
    val potionTypes = PotionType.entries.map { it.name.lowercase(Locale.ROOT) }
    val completion = MarketSearchSuggestions(itemNames, enchantments, potionTypes)
    return SuggestionProvider { _, builder ->
        completion.matching(builder.remaining).forEach(builder::suggest)
        builder.buildFuture()
    }
}
