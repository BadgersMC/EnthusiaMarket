# Potion shulker stock matching

When a sell or barter shop lists a non-empty shulker containing only potions, Market shall count an otherwise identical box with the same potion types, effects, and quantities even when slot order or custom potion color differs. Market shall preserve potion delivery form, strength, duration, custom effects, and other item components. Market shall use this rule for stock display, stock attribution, and outgoing item selection, and deliver the actual stocked shulker. Existing payment and capacity checks shall retain their current behavior.

Baseline on local Paper 26.2 with the matcher from Market 1.0.94 (`20e2d3d`): identical contents counted as stock. Slot reordering, a color-only change, and a duration change each returned zero stock. Probe run `20261208T133004Z-430bf7357a`.

The matcher compares potion-only boxes by potion quantities and compares the outside of the box separately. The potion key drops only custom color. Trade extraction uses the actual matching box. Barter compensation returns the delivered stacks by their actual metadata and only restores quantities successfully reclaimed.

Local Paper 26.2 probe `20261208T133848Z-6fa427955d` accepted color and slot-order changes. It rejected a longer-duration potion, different counts or contents, renamed potions or shulkers, splash versus drinkable substitutions, and reordered mixed-content boxes. It removed the stocked variant and returned that exact variant as the trade product. The probe exercised the matcher and inventory extraction in a local server. Native player acceptance remains pending.

MockBukkit does not implement the relevant shulker component equality, so the live Paper fixture is the behavioral proof for item components. Gradle covers stock refresh, availability, contribution accounting, trade flows, and rollback. Local Gradle used an external Gson classpath-ordering init script. No project-local EARS validator was present.

## Saved listing regression on 26.3

The live 1.0.108 matcher accepted reordered and color-variant potions against a raw item, but rejected the same valid stock after the listing went through Market serialization. On the tested 26.3 branch, saving added an explicit zero-damage component to the box. The fallback compared the stored and stocked shells literally, so matching potion interiors did not help.

On a fresh loopback Leaf 26.3 barrel, the exact live matching classes counted zero of two valid boxes. The candidate counted both and returned the original stocked items, not normalized replacements. A separately saved template with empty metadata also counted the equivalent box. Real nonempty metadata, changed quantities, delivery form, duration, meaningful damage, names, different box material and reordered mixed contents still did not match. Strict incoming payment and outgoing armor cases retained their previous results. Native player and production acceptance remain separate.

Fixture: [MarketStockAcceptance.java](../tools/native-stock/MarketStockAcceptance.java). No production data was used.
