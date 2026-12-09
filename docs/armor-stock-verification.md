# Armor shop stock matching

When a sell or barter shop lists player armor, Market shall count the same armor when only the prior anvil work penalty differs. Market shall retain the existing equivalence between absent and zero damage. The armor material, actual damage, enchantments, name, trims, and other components shall still match. Market shall deliver the actual armor from stock and preserve its original metadata during compensation. Payment and inventory capacity checks use their existing comparison rules.

The isolated Paper 26.2 baseline (`20261208T132624Z-22460974a4`) confirmed that Market 1.0.94 counts fresh or zero-damage armor and rejects the same armor with only a `repair_cost` difference. The affected PROD items were not used as fixtures.

The patch uses Paper's component comparison and excludes only prior anvil work for trimmable player armor. Local Paper 26.2 probe 20261208T141007Z-49b7eda308 accepted otherwise matching armor at full and partially worn durability. It rejected different damage, a removed damage component, changed enchantments, custom names, trims, and a sword with different anvil work. It confirmed exact armor removal and preserved the payment matcher.

All 60 focused Gradle tests passed with the local Gson classpath ordering init script. The change is based on PR #75 to reuse its outgoing stock, delivery, and compensation paths, and the armor PR contains only the incremental changes. No project-local EARS validator was present. Native player acceptance is pending.

## Empty custom data

When player armor differs only by an explicitly empty custom-data compound, Market shall count and deliver it as the advertised armor. Nonempty custom data and other meaningful components must still match.

A read-only inspection of Stall 7 found 13 of 27 helmets carried the empty compound. The sign and public stock feed both counted 14. The isolated fixture constructs the two armor variants independently and exercises both directions of the saved-template match.

The empty component alone still matched on Paper 26.2 and 26.3. With a different repair penalty on the saved listing, Market 1.0.98 counted 14 of 27 in the synthetic fixture. The candidate counted all 27 on Paper 26.2, rejected nonempty custom data, and preserved actual damage, names, trims, enchantments, and payment matching. The saved live item was unavailable for direct comparison. Only outgoing armor matching normalizes a clone after the standard comparison fails.

Paper 26.2 evidence: baseline mixed count 20261209T204215Z-531b67db8d and candidate 20261209T204300Z-aba67331d3. Paper 26.3 baseline with the completed fixture: 20261209T204358Z-807d8289c3. Focused Gradle checks passed for armor matching, inventory delivery, and container trades. No project-local EARS or state helper was present.
