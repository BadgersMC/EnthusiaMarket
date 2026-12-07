# Enchanted book search

When a player searches by enchantment, Market shall find searchable listings containing an enchanted book with that stored enchantment. If a level is supplied, the stored level shall match exactly. Existing item and category selectors, shop visibility, and supported container scanning still apply.

Acceptance covers both greedy command entry points, Roman and numeric levels, multi-enchantment books, nested books, and rejection of renamed items and enchanted gear. Enchantment queries use listing data and have no material-level price ticker. This checkout has no project-local EARS validator or SPEAR state helper.

Baseline: 16 service tests ran on the unchanged matcher, with two expected failures for direct and nested book searches.

Implementation: both commands parse the query once and pass it to the existing matcher. The matcher uses the stored enchantment key and level from Paper's EnchantmentStorageMeta and keeps the existing container depth and scan limits. Plain queries retain material/category matching. The explicit enchant: selector searches books only and disables the material ticker. No data migration, permissions, or companion API changes are required.

The mobile preview uses fictional listings to demonstrate the search results and empty state. Native Java/Bedrock client acceptance remains pending. No production deployment or restart was performed.

## Enchantment tab completion

Both Market search commands shall suggest registered enchantment names from a partial query. When the player types a space after a full name, the commands shall suggest levels supported by the registry. Completing a suggestion shall produce a query accepted by the existing parser. Material and category selectors retain their existing suggestions.
All 33 focused completion, command registration, query, material, and shop-search tests passed with a local Gradle init script prioritizing the resolved Gson dependency over the older copy on this machine's classpath. The completion test exercises both command paths with Brigadier and MockBukkit's registry. A mobile browser check confirmed that typing, Tab, and touch selection work in the simulation. Native Minecraft client acceptance remains pending.

## BadgersMC upstream port

All 32 focused tests passed on BadgersMC `main` at `57704f1` with the port applied. The port reuses the parsed query in the upstream results presenter, retains the existing auction suggestions and category casing, and uses the repository’s pinned LumaGuilds 3.0.39 companion. Local verification used the Gson classpath ordering described above.
