# Armor shop stock matching

When a sell or barter shop lists player armor, Market shall count the same armor when only the prior anvil work penalty differs. Market shall retain the existing equivalence between absent and zero damage. The armor material, actual damage, enchantments, name, trims, and other components shall still match. Market shall deliver the actual armor from stock and preserve its original metadata during compensation. Payment and inventory capacity checks use their existing comparison rules.

The isolated Paper 26.2 baseline (`20261208T132624Z-22460974a4`) confirmed that Market 1.0.94 counts fresh or zero-damage armor and rejects the same armor with only a `repair_cost` difference. The affected PROD items were not used as fixtures.

The patch uses Paper's component comparison and excludes only prior anvil work for trimmable player armor. Local Paper 26.2 probe 20261208T141007Z-49b7eda308 accepted otherwise matching armor at full and partially worn durability. It rejected different damage, a removed damage component, changed enchantments, custom names, trims, and a sword with different anvil work. It confirmed exact armor removal and preserved the payment matcher.

All 60 focused Gradle tests passed with the local Gson classpath ordering init script. The change is based on PR #75 to reuse its outgoing stock, delivery, and compensation paths, and the armor PR contains only the incremental changes. No project-local EARS validator was present. Native player acceptance is pending.
