package net.badgersmc.em.application

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class MarketSearchSuggestionsTest {
    private val suggestions = MarketSearchSuggestions(listOf("DIAMOND", "POWERED_RAIL", "STONE"), listOf(
        MarketSearchSuggestions.EnchantmentOption("minecraft", "mending", 1),
        MarketSearchSuggestions.EnchantmentOption("minecraft", "sharpness", 5),
        MarketSearchSuggestions.EnchantmentOption("minecraft", "binding_curse", 1),
        MarketSearchSuggestions.EnchantmentOption("minecraft", "fire_aspect", 2),
        MarketSearchSuggestions.EnchantmentOption("minecraft", "power", 5),
        MarketSearchSuggestions.EnchantmentOption("market_test", "custom", 3),
    ))

    @Test fun `completes enchantment names alongside existing material and category matches`() {
        assertEquals(listOf("Mending"), suggestions.matching("men"))
        assertEquals(listOf("Curse of Binding"), suggestions.matching("curse of b"))
        assertEquals(listOf("Fire Aspect"), suggestions.matching("fire a"))
        assertEquals(listOf("POWERED_RAIL", "Power"), suggestions.matching("pow"))
        assertEquals(listOf("category:Stone", "category:Storage"), suggestions.matching("category:sto"))
        assertEquals(listOf("item:STONE"), suggestions.matching("item:sto"))
    }

    @Test fun `suggests valid exact levels after a complete name`() {
        val sharpness = suggestions.matching("sharpness ")
        assertEquals(listOf("Sharpness I", "Sharpness II", "Sharpness III", "Sharpness IV", "Sharpness V"), sharpness)
        assertEquals((1..5).toList(), sharpness.map { MarketSearchQuery.parse(it)?.bookEnchantment?.level })
        assertEquals(listOf("Sharpness IV"), suggestions.matching("sharpness iv"))
        assertEquals(listOf("fire_aspect 2"), suggestions.matching("fire_aspect 2"))
        assertEquals(emptyList(), suggestions.matching("sharpness 6"))
    }

    @Test fun `suggests searchable potion names and track titles`() {
        val named = MarketSearchSuggestions(
            listOf("MUSIC_DISC_PIGSTEP", "MUSIC_DISC_CREATOR_MUSIC_BOX"),
            emptyList(),
            listOf("strength", "strong_strength", "long_swiftness"),
        )
        assertEquals(listOf("Strength", "Strength II"), named.matching("str"))
        assertEquals(listOf("potion:Speed Long"), named.matching("potion:spee"))
        assertEquals(listOf("Pigstep"), named.matching("pig"))
        assertEquals(listOf("disc:Creator (Box)"), named.matching("disc:cre"))
        assertNotNull(MarketSearchQuery.parse(named.matching("disc:cre").single()))
    }

    @Test fun `respects book-only and namespaced query syntax`() {
        assertEquals(listOf("enchant:Sharpness"), suggestions.matching("EnChAnT:sha"))
        assertEquals(listOf("enchant:Sharpness V"), suggestions.matching("enchant:sharpness v"))
        assertEquals(listOf("enchant:minecraft:sharpness V"), suggestions.matching("enchant:minecraft:sharpness v"))
        val custom = suggestions.matching("enchant:market_test:cus").single()
        assertEquals("enchant:market_test:custom", custom)
        assertEquals("market_test:custom", assertNotNull(MarketSearchQuery.parse(custom)?.bookEnchantment).key.toString())
        assertEquals(emptyList(), suggestions.matching("custom"))
    }
}
