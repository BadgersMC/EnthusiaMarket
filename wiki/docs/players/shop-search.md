---
title: Shop search
audience: player
topic: shop-search
summary: Find shops buying or selling items, including colored shulkers and container contents.
keywords: [shop, search, find, lookup, query]
related: [buy-sell-trade, shop-creation]
updated: 2026-10-08
---

# Shop search

Find shops selling what you need — or buying what you have.

```text
/shop search <item>
/finditem <item>
```

## Sell to a buy stall

Use `/finditem buy` to browse all buy orders, or `/finditem buy diamond` to find stalls buying diamonds. The Shop Type hopper skips directions with no matching results.

To set a purchase limit, select a BUY shop in `/shop edit`. Left-click the chest to raise the limit and right-click to lower it. Hold Shift to change it by 64. Save the edit. On Bedrock, enter the number in the storage limit field and submit. Zero means unlimited.

The limit counts matching items in the container, including items added by hand or hopper. For example, if the limit is 64 and the container holds 52, the shop can buy three batches of four. Removing stock frees room immediately. Trades still require space and funds.

## Basic search

Type any Minecraft item name or prefix. Tab-complete suggests material names and categories matching your typed prefix, case-insensitively. Existing individual searches continue to work.

```text
/shop search diamond
/shop search ender_pearl
/shop search oak_log
/shop search category:combat
/shop search item:stone
```

Results open in a GUI showing:

- The item and shop direction (BUY/SELL/TRADE).
- Per-trade amount, price, and remaining stock.
- Shop owner and location.

## Enchanted books

Type part of an enchantment name and press Tab to complete it. Type a space after the name to see its supported levels. Use a Roman numeral or number to match an exact level. Leave the level off to accept any level.

```text
/finditem Mending
/finditem Sharpness V
/shop search Fire Aspect 2
/finditem enchant:power V
```

Market checks the enchantments stored on the book, including books inside searchable shulkers and bundles. Use the `enchant:` prefix to search only books when an enchantment name also matches an item name or prefix. Use `item:enchanted_book` to find all enchanted books.

## Potions

Search by potion name, optionally followed by its level. Use `potion:` to search only for potions. You can also specify `splash`, `lingering`, or `drinkable` before the name.

```text
/finditem Strength II
/finditem potion:splash strength 2
/finditem potion:extended strength
```

Potion searches include items inside searchable shulkers and bundles. Potion shop signs show the potion name and level, such as **Strength II**.

## Music discs

Use `/finditem Discs` to browse shops trading music discs, including discs in searchable shulkers or bundles. Tab completion offers **Discs**. Search by track title or use `disc:` to match a specific record, including numbered discs.

```text
/finditem Discs
/finditem category:Discs
/finditem Pigstep
/finditem disc:creator (music box)
/finditem disc:5
```

The shop sign displays the track title. Long titles may be shortened to fit.

## Filter by direction

Click **Shop Type** (the hopper in the top row) to cycle through:

- **All shop types:** the default combined results.
- **Shop sells (you buy):** only shops selling the item to you.
- **Shop buys (you sell):** only shops buying the item from you.

The filter stays selected when you sort, change the out-of-stock toggle, or move between pages. Changing shop type returns to page one. Existing trade shops remain in the combined view; this search control does not enable barter.

## Categories and exact items

Use `category:<name>` to select a defined group, or `item:<material>` for one exact Minecraft material. For example, `category:stone` includes stone building families, while `item:stone` finds only Stone. `item:diamond` excludes diamond tools and armor; plain `diamond` keeps the existing prefix search. Namespace forms such as `item:minecraft:stone` also work. Unknown explicit categories do not fall back to item-name matching.

| Category | Includes |
| --- | --- |
| `tools` | Mining/farming/utility equipment; existing sword inclusion retained |
| `combat` | Weapons, armor, arrows, shields, totems and combat consumables |
| `weapons`, `armor` | Offensive equipment; wearable protection including horse/wolf armor and elytra |
| `foliage`, `flowers` | Plants/leaves/moss/fungi; a narrower flower group |
| `wood`, `stone` | Defined building families and their variants |
| `redstone` | Components, automation and input/output blocks |
| `building`, `decoration`, `lighting` | Building materials; decoration; light sources |
| `food`, `farming` | Edible items; crops/seeds/growing supplies |
| `ores`, `ore_blocks`, `materials` | Existing broad ore/resource group; ore blocks/ancient debris; crafting resources |
| `potions`, `brewing`, `enchanting` | Potion items; ingredients/equipment; books/enchanting supplies |
| `discs` | Complete music discs |
| `storage`, `shulker` | Containers including bundles; all shulker-box colors |
| `transport`, `workstations`, `drops` | Travel/rails; crafting/processing blocks; mob drops |
| `wool` | All 16 wool block colors; does not include carpets or banners |
| `dyes` | All 16 dye items; does not include raw dye ingredients |

Groups overlap deliberately: axes are Tools, Weapons and Combat; flowers are Flowers, Foliage and Decoration. Classification uses the actual material, not an item's custom display name. Enchanting does not mean every enchanted tool; look up the tool's category or material.

Bare aliases still work (`tool`, `weapon`, `armour`, `potion`, `ore`, `flower`, `stones`, `shulker_box`). Legacy bare queries retain their old item-prefix coverage as well as expanded category membership. Use explicit `category:wood` to exclude incidental names such as wooden tools or mushroom stems, and `category:redstone` to exclude redstone ore. The legacy broad `ores` group is preserved; `ore_blocks` narrows it without removing old searches.

### Stone and flowers

Search `stone` or `stones` for stone building blocks and their slabs, stairs, walls and other building variants. This includes cobblestone, granite, diorite, andesite, deepslate, tuff, blackstone, basalt, calcite, dripstone blocks and end stone. Stone tools, stonecutters, ores, redstone and glowstone are excluded. Use `stone_sword` or another material name to search those items directly.

Search `flower` or `flowers` for flower items, including tall flowers, petals, eyeblossoms, wildflowers, cactus flowers, spore blossoms and flowering azalea. Seeds, dyes, flower pots and leaves are excluded. Both categories also find matching contents inside supported shulker boxes and bundles, while respecting shop search opt-outs.

```text
/shop search stone
/finditem flowers
```

## Pagination

Use the previous/next arrows at the bottom to change pages. The menu shows 36 results per page. The stock toggle shows or hides empty selling shops; buying shops can be listed with empty containers because you supply their items. Capacity and owner funds are checked when trading.

## Shulkers and container contents

`shulker` and `shulker_box` find uncolored boxes and every colored variant. A specific query such as `red_shulker_box` stays color-specific. Searches also inspect supported shulker and bundle contents, so searching for `gunpowder` can find a shop selling a box containing it. The result identifies the matched contents; the shop still trades its configured box or bundle.

## What shops are searchable

New shops are **searchable by default**. Shop owners can toggle this in the edit GUI (`/shop edit`). The server can change the default via the `shop.search.default` config key.

## Tips

Click a search result for a private particle direction guide to the shop. It lasts up to 60 seconds by default and stops when you arrive. Cancel it with `/shop trail stop`; selecting another shop replaces it. Guides are limited to nearby shops in your current world. They point toward the destination rather than finding a safe route around walls, so use normal paths. Staff retain normal-click teleport; shift-click starts a guide.

With destination outlines enabled, the selected stall gains a private gold particle perimeter when you are within 24 blocks of the shop, plus a marker above the selected shop. Direction particles stop on arrival; the outline stays for ten seconds by default. Operators can change color, size, distance, height, density, timing, marker and caps or disable the outline. It is a particle boundary, not a continuous glow through walls. Missing region geometry leaves the direction guide working. Cancellation stops both; nearby players cannot see your private highlight.

- **Sell search** means you're looking to BUY from shops that SELL. You're the customer.
- **Buy search** means you're looking to SELL to shops that BUY. You're the supplier.
- Results use the recorded matching stock count. Refreshing the search captures newer shop data; the trade checks current availability.
