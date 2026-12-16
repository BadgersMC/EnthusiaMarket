
# Requirements — EnthusiaMarket

## REQ-415 - Safe stall-region removal and non-overlap

**Unwanted.** WHEN an operator previews a stall air volume that intersects
another registered stall interior, THE SYSTEM SHALL remove only the shared
blocks from the draft, report the number removed, and leave existing stall
regions unchanged. IF no draft interior remains, THE SYSTEM SHALL reject the
preview. Confirmation SHALL save exactly the geometry shown by a fresh preview
and SHALL require a new preview if that geometry changes. WHEN an operator
removes a Market stall region, THE SYSTEM SHALL remove only an `UNOWNED` stall
with no persisted references, remove its exact WorldGuard root and air-piece
regions, and restore the WorldGuard regions if the Market record cannot be
removed.

## REQ-416 - Audit existing stall-region overlaps

**Event-driven.** WHEN an authorized operator runs `/em region audit`, THE
SYSTEM SHALL report every pair of canonical stall regions whose actual
WorldGuard volumes share one or more blocks. The report SHALL identify legacy
region pairs it cannot safely inspect within the bounded scan budget, and SHALL
only report a clear audit when every canonical stall pair was checked. The
audit SHALL NOT modify region geometry.

## REQ-418 - Stall-wide find guidance and locator artwork

**Event-driven.** WHEN a player follows `/findstall <stall>` THE SYSTEM SHALL guide to the nearest point of that stall's actual region geometry and SHALL recognize arrival anywhere inside any volume belonging to that stall, including disjoint floor pieces. The locator SHALL use the supplied stall artwork when its Nexo add-on is installed and accepted, and SHALL retain the vanilla fallback when that resource pack is unavailable.

## REQ-394 - Optional history pages

**Event-driven.** WHEN a player invokes shop history, all, today, or a complete
date range without an explicit page THE SYSTEM SHALL dispatch the existing
history reader with page one while retaining explicit pages, required range
dates, ownership scope, permission checks and player-only validation.

**Date:** 2026-05-24
**Status:** Bootstrap (emitted by `/spear:init`; extend via `/spear:spec`)
**EARS subset enforced:** Ubiquitous, Event-driven, State-driven, Unwanted. Optional Feature pattern (`WHERE …`) accepted without validation.

Each requirement carries a stable ID. Tasks reference requirements by ID. New requirements append at the next free integer ID (three-digit padded); IDs are never re-used or renumbered.

---

## REQ-386 - Live purchase stock

**Event-driven.** WHEN a purchase or bulk menu is rendered THE SYSTEM SHALL calculate available sale and barter quantities from the current shop container, fail closed if it cannot read the item or container, and preserve existing buy and administrator shop behavior; transaction checks remain authoritative.

## Accepted history filters (8 October 2026)

### REQ-356 - Today and retained history

**Event-driven.** WHEN a player selects today or all in shop history THE SYSTEM SHALL show only their owner-or-buyer transactions in the selected period with stable newest-first pagination and preserve the existing history page command.

### REQ-357 - Inclusive calendar-date range

**Event-driven.** WHEN a player supplies valid ISO start and end dates THE SYSTEM SHALL include both calendar dates in the server timezone using an inclusive start and exclusive next-day boundary before pagination.

### REQ-358 - Validation and retained-data boundary

**Unwanted.** IF dates are malformed or reversed THEN THE SYSTEM SHALL reject the request before querying storage and explain valid syntax without changing retention, permissions, unread notification state or other players' visibility.

## Product (what the system is for)

### REQ-402 — Capture sale-time attribution

**Event-driven.** WHEN archive capture is enabled and an eligible completed shop sale is recorded THE SYSTEM SHALL retain its sale-time stall identifier and verified guild identifier without consulting future ownership.

### REQ-403 — Preserve legacy sale history

**Unwanted.** IF a historical transaction or pending version-one outbox record has no sale-time attribution THEN THE SYSTEM SHALL retain it without inventing stall or guild attribution.

### REQ-404 — Durable attributed delivery

**Event-driven.** WHEN an attributed sale is retried after an interrupted history delivery THE SYSTEM SHALL preserve its attribution and existing idempotent receipt semantics.

### REQ-405 — Restrict public sales projection

**Unwanted.** IF a transaction's currency, eligibility or attribution is unverified THEN THE SYSTEM SHALL exclude unsupported fields or records from the public sales feed.

WHEN a sale item differs from its default stack only by an explicit zero-damage value THE SYSTEM SHALL treat it as unmodified for public sale eligibility.

### REQ-406 — Default-off attributed capture

**State-driven.** WHILE archive capture is disabled THE SYSTEM SHALL record shop history through the legacy unattributed version-one outbox path, even if the completed trade event contains sale-time attribution. Enabling the HTTP listener alone SHALL NOT enable capture. Existing attributed pending records SHALL remain readable and SHALL NOT be rewritten or discarded.

### REQ-001 — Stall marketplace as core product

**Ubiquitous.** THE SYSTEM SHALL expose WorldGuard regions as rentable or ownable market stalls for individual players and guilds.

### REQ-002 — Admin region import

**Event-driven.** WHEN an operator runs the admin import command THE SYSTEM SHALL idempotently register every WorldGuard region matching the configured world and prefix as a stall.

### REQ-003 — Rent collection

**Event-driven.** WHEN the configured rent collection interval elapses THE SYSTEM SHALL debit each rented stall's owner balance by the computed rent amount.

### REQ-004 — Default eviction

**Unwanted.** IF a stall owner balance is insufficient to cover rent at collection time THEN THE SYSTEM SHALL mark the stall as in default and evict the owner after the grace period configured for that stall.

> **Backlog (REQ-280, post-release):** the grace-expiry path is intended to fire an *emergency
> auction* for the stall rather than evict directly to UNOWNED. Not built for the current
> release — see REQ-280.

### REQ-005 — Sign shop creation (superseded 2026-05-24 by REQ-012)

**Event-driven.** WHEN a player places a shop sign inside a stall they own or rent THE SYSTEM SHALL register the sign as a buy or sell endpoint scoped to that stall region.
**Status:** Deprecated/superseded 2026-05-24 by REQ-012.
**Note:** Replaced by container-linked wall sign creation (REQ-012).

### REQ-006 — Shop sign transaction (superseded 2026-05-24 by REQ-013)

**Event-driven.** WHEN a player interacts with a registered shop sign with a valid item and balance THE SYSTEM SHALL transfer the item and the price atomically between buyer and seller.
**Status:** Deprecated/superseded 2026-05-24 by REQ-013.
**Note:** Replaced by GUI-based shop trade with container inventory (REQ-013).

### REQ-007 — Auction creation

**Event-driven.** WHEN a player runs the auction create command with a held item and a valid duration THE SYSTEM SHALL escrow the item and open an auction lot for that duration.

### REQ-008 — Anti-snipe bid extension

**Event-driven.** WHEN a winning bid is placed within the anti-snipe window before an auction closes THE SYSTEM SHALL extend the auction end time by the configured anti-snipe duration.

### REQ-009 — Auction settlement

**Event-driven.** WHEN an auction reaches its end time without further bids THE SYSTEM SHALL transfer the escrowed item to the high bidder and pay the seller the winning amount minus the configured fee.

### REQ-010 — Guild stall ownership

**State-driven.** WHILE a stall is owned by a guild THE SYSTEM SHALL authorize all guild members with the configured rank to manage the stall's signs and auctions.

### REQ-011 — Bedrock player UI

**Event-driven.** WHEN a Bedrock player opens a stall or auction menu THE SYSTEM SHALL render the interaction as a Cumulus form instead of a Java inventory GUI.

### REQ-012 — Container-linked sign creation

**Event-driven.** WHEN a player left-clicks a wall sign attached to a container block while sneaking within a stall they own or rent THE SYSTEM SHALL open a creation GUI to register the sign and link it to the container as a buy or sell endpoint.

### REQ-013 — Shop trade via GUI

**Event-driven.** WHEN a player right-clicks a registered shop sign THE SYSTEM SHALL open a trade GUI showing the item, price, and stock, and execute the transaction from the linked container's real inventory.

### REQ-014 — IFramework GUI rendering

**Ubiquitous.** THE SYSTEM SHALL render all Java player shop menus using the IFramework library (com.github.stefvanschie.inventoryframework:IF:0.11.6).

### REQ-015 — Sign and container destruction

**Unwanted.** IF a player attempts to break a sign linked to a shop or a container linked to a shop THEN THE SYSTEM SHALL cancel the break and either open the edit menu (for owners) or notify the player (for non-owners).

### REQ-016 — Explosion cleanup

**Event-driven.** WHEN an explosion destroys a container or sign linked to a shop THE SYSTEM SHALL delete the shop record to prevent orphaned data.

### REQ-017 — Container stock tracking

**Event-driven.** WHEN the inventory of a linked container changes THE SYSTEM SHALL update the shop sign's visible stock count.

### REQ-018 — Shop trust system

**Ubiquitous.** THE SYSTEM SHALL allow shop owners to add and remove trusted players who can edit the shop's item and price without owning the stall.

### REQ-019 — Hopper control

**Ubiquitous.** THE SYSTEM SHALL allow per-shop configuration of hopper input and output into the linked container.

---

### REQ-023 — Shop freezing

**Ubiquitous.** THE SYSTEM SHALL allow shop owners and admins to freeze a shop, preventing all trades until unfrozen.

### REQ-024 — Guild-owned shop creation via command

**Event-driven.** WHEN a guild member with MANAGE_GUILD_SETTINGS runs `/guild setshop` while targeting a valid EM shop container THE SYSTEM SHALL register the shop as guild-owned by storing the guild ID and player creator ID.

### REQ-025 — Guild shop income routing

**Event-driven.** WHEN a trade completes at a guild-owned shop in PHYSICAL or BOTH bank mode THE SYSTEM SHALL deposit the proceeds into the guild vault service instead of the player's Vault economy balance.

### REQ-026 — Shop lifecycle Bukkit events

**Event-driven.** WHEN a shop is created, deleted, or its stock is depleted THE SYSTEM SHALL fire a corresponding Bukkit event with the shop owner UUID for external plugin consumption.

### REQ-027 — Shop transaction Bukkit events

**Event-driven.** WHEN a shop transaction completes THE SYSTEM SHALL fire a Bukkit PostShopTransactionEvent containing buyer, seller ID, item, quantity, and price.

---

## Interfaces & contracts

### REQ-020 — Persistence backend

**Ubiquitous.** THE SYSTEM SHALL persist all stall, sign, and auction state to a JDBC datasource configured as either SQLite (default) or MariaDB.

### REQ-021 — Vault economy contract

**Ubiquitous.** THE SYSTEM SHALL route all currency debits and credits through the Vault Economy provider with no direct balance mutation elsewhere.

### REQ-022 — Admin command surface

**Ubiquitous.** THE SYSTEM SHALL expose administrative subcommands under `/enthusiamarket` (alias `/em`) gated by the `enthusiamarket.admin` permission.

### REQ-028 — Mass auction launch

**Event-driven.** WHEN an administrator executes `/em auction startall <startingBid> [duration]` THE SYSTEM SHALL create a single open auction with the same starting bid and end time for every stall currently in the `UNOWNED` state, transition each affected stall to `AUCTIONING`, skip stalls that already have an open auction, and report the counts of created, skipped, and errored stalls.

### REQ-419 — Batch mass auction launch

**Event-driven.** WHEN an administrator executes `/em auction startall <startingBid> [duration] [batchSize]` with a positive batch size THE SYSTEM SHALL process eligible unowned stalls in ascending stall-ID order until it has created up to that many auctions, continuing past skipped or errored stalls, and report created, skipped, errored, and unprocessed candidate counts. WHEN batch size is omitted, existing REQ-028 all-at-once behavior SHALL remain unchanged.

**Unwanted.** IF a supplied batch size is less than one THEN THE SYSTEM SHALL reject the request before changing auction or stall state.

### REQ-029 — Live auction browser menu

**Event-driven.** WHEN a player executes `/em auctions` THE SYSTEM SHALL open a paginated GUI listing every open auction with its stall id, current high bid, time remaining, and a sort toggle cycling through `HIGHEST_BID`, `LOWEST_BID`, `ENDING_SOON`, and `ENDING_LATEST`, refreshing its contents at least once per second while the menu remains open.

### REQ-283 — Shop search item tab-completion

**Event-driven.** WHEN a player tab-completes the item argument of `/shop search` THE SYSTEM SHALL suggest the names of item materials whose name starts with the typed prefix, case-insensitively.

### REQ-284 — Default stall ownership limit

**State-driven.** WHILE a player holds no `enthusiamarket.limit.<group>` permission THE SYSTEM SHALL apply the configured default stall limit rather than treating the player as having unlimited stalls.

### REQ-285 — Stall region piston protection

**Event-driven.** WHEN a stall region is provisioned THE SYSTEM SHALL deny piston block movement in the region so blocks and items cannot be pushed across the stall boundary.

### REQ-286 — Rent pre-payment cap

**Unwanted.** IF a player attempts to extend a stall's rent beyond the configured maximum number of pre-paid periods ahead THEN THE SYSTEM SHALL reject the extension.

### REQ-287 — Live rent countdown on signs

**State-driven.** WHILE a stall is OWNED or in GRACE THE SYSTEM SHALL re-render its purchase sign on a fixed interval so the displayed rent countdown stays current.

### REQ-288 — Stall identifier display

**Event-driven.** WHEN a stall's purchase confirmation or info card is shown THE SYSTEM SHALL display the stall's identifier so players can tell stalls apart.

> **REQ-ID note:** 281/282 reserved by `perf/hopper-shop-index` (PR #61) and 283 by `feat/shop-search-tab-complete` (PR #62); this batch uses 284–288 to avoid merge collisions. Flat-rent ($/period) is a config change to REQ-003, no new REQ.

---

## Non-functional

### REQ-040 — Atomic economy operations

**Unwanted.** IF an item transfer fails during a shop or auction settlement THEN THE SYSTEM SHALL roll back the corresponding economy operation within the same transaction boundary.

### REQ-041 — Vault unavailable degradation

**Unwanted.** IF the Vault economy provider is unavailable at plugin enable THEN THE SYSTEM SHALL disable rent collection, sign shops, and auctions and log a single startup error.

### REQ-042 — Migration idempotency

**Ubiquitous.** THE SYSTEM SHALL apply database migrations in versioned order and skip any migration whose version is already recorded.

### REQ-043 — Server thread safety

**Ubiquitous.** THE SYSTEM SHALL execute all Bukkit world, inventory, and entity mutations on the main server thread.

### REQ-281 — Hopper control without per-event database I/O

**Event-driven.** WHEN an InventoryMoveItemEvent fires THE SYSTEM SHALL resolve the shop status and hopper permissions of the source and destination containers from an in-memory index without querying the database on the server thread.

### REQ-282 — Shop container index reflects persisted state

**Ubiquitous.** THE SYSTEM SHALL maintain an in-memory shop container index that reflects every persisted shop container location, rebuilt from persistent storage on plugin enable and updated whenever a shop is created, updated, or deleted.

---

## ARM-inspired feature set (Phase 5)

Reference: study of `advanced-region-market` (ARM) plugin. Eight features selected for adoption: member system, limit groups, entity limits, region info, particle border, sign click actions, sell offers, schematic-based reset.

### Member system

#### REQ-200 — Stall member roster

**Ubiquitous.** THE SYSTEM SHALL maintain a per-stall member list (set of player UUIDs) distinct from the owner, persisted alongside the stall record.

#### REQ-201 — Member cap by region kind

**Ubiquitous.** THE SYSTEM SHALL enforce a configurable `maxMembers` value per stall (-1 = unlimited) and reject member additions that would exceed it.

#### REQ-202 — Member commands

**Event-driven.** WHEN the owner executes `/em stall members add|remove|list <player>` THE SYSTEM SHALL mutate the roster, sync the change to the underlying WorldGuard region's member list, and persist.

#### REQ-203 — Member permission inheritance

**State-driven.** WHILE a player is a member of a stall THE SYSTEM SHALL grant them WorldGuard build/interact permissions inside the stall region (delegated to WorldGuard via region member assignment).

### Limit groups

#### REQ-210 — Limit group config block

**Ubiquitous.** THE SYSTEM SHALL load named limit groups from `enthusiamarket.yaml` under `limits.<group-name>` with fields `total: Int` and `regionkinds: Map<String, Int>` where -1 means unlimited.

#### REQ-211 — Limit group assignment via permission

**Ubiquitous.** THE SYSTEM SHALL resolve a player's effective limit by intersecting every limit group whose permission node (`enthusiamarket.limit.<group-name>`) the player holds and taking the best value per dimension.

**State-driven.** WHILE an administrator-configured `limits.market1` group exists THE SYSTEM SHALL recognize an exact effective `arm.member.limit.market1` reward grant when no effective `enthusiamarket.limit.market1` override exists. The alias SHALL NOT create a group, change any configured limits, or match another legacy node or wildcard.

#### REQ-212 — Limit enforcement on stall acquisition

**Unwanted.** IF a player would exceed their effective total or kind-specific limit by acquiring a stall THE SYSTEM SHALL reject the acquisition with a translated lang message.

#### REQ-213 — Admin bypass

**Ubiquitous.** THE SYSTEM SHALL grant unlimited stall ownership to any player holding `enthusiamarket.admin.bypasslimit`.

### Entity limits

#### REQ-220 — Entity limit groups by region kind

**Ubiquitous.** THE SYSTEM SHALL associate each region kind with an entity limit group declaring per-entity caps (e.g. `villager: 5`, `armor_stand: 10`, `_total: 50`).

#### REQ-221 — Entity limit enforcement

**Unwanted.** IF a mob/entity spawn or item-frame placement inside a stall would exceed the active entity limit group's per-type or total cap THE SYSTEM SHALL cancel the event.

#### REQ-332 — Configurable unlimited item frames

**Ubiquitous.** THE SYSTEM SHALL default `item_frame` and `glow_item_frame` to `-1` (unlimited) in every bundled entity limit group.

**Optional.** WHERE an item-frame type has an effective negative cap THE SYSTEM SHALL permit its placement without applying the shared `_total` cap. WHERE its effective cap is nonnegative THE SYSTEM SHALL enforce both its per-type cap and the shared total cap, including zero prohibiting placement. Other entity types SHALL retain their existing limits and counting semantics. Existing operator configuration SHALL be preserved.

#### REQ-222 — Per-stall entity-limit override

**Optional.** THE SYSTEM SHALL allow admins to grant individual stalls extra entity allowance (`extraEntities[<type>]`, `extraTotal`) via `/em stall entitylimit set`.

### Region info command

#### REQ-230 — Player-facing region info

**Event-driven.** WHEN a player executes `/em stall info <stall>` THE SYSTEM SHALL send the player a translated info card showing: stall id, region kind, owner, member count, current rent, time until next rent collection, dimensions in blocks, state, and whether the stall is currently available to claim.

#### REQ-231 — Region info from sign right-click

**Event-driven.** WHEN a player right-clicks a stall purchase sign while not currently the owner THE SYSTEM SHALL invoke the same info card displayed by REQ-230.

### Particle border preview

#### REQ-240 — Particle outline on stall selection

**Event-driven.** WHEN a player executes `/em stall outline <stall>` THE SYSTEM SHALL render a particle border tracing the stall's WorldGuard region for a configurable duration (default 10s) visible only to that player.

#### REQ-241 — Particle outline performance bound

**Ubiquitous.** THE SYSTEM SHALL emit at most `particles.maxPerTick` particles per server tick across all active outlines (default 200) and degrade by reducing particle density rather than dropping outlines entirely.

### Sign click actions

#### REQ-250 — Stall purchase signs

**Ubiquitous.** THE SYSTEM SHALL support placing physical signs in the world linked to a stall such that right-clicking the sign triggers a claim/extend/buy action appropriate to the stall's state, and the sign's text is auto-rendered from a translated template.

When a member confirms a guild buyout at a vacant stall sign, Market shall verify the displayed guild and the member’s shop-management and withdrawal permissions, debit the purchase price from that guild bank, and award the stall only after payment succeeds. If ownership persistence fails, Market shall refund the same bank. Personal buyouts use the buyer’s wallet.

#### REQ-251 — Sign creation workflow

**Event-driven.** WHEN an admin (or stall owner where permitted) creates a sign whose first line matches the configured trigger token (e.g. `[em]`) and whose second line names an existing stall THE SYSTEM SHALL register the sign as a linked purchase sign, sync its text on creation, and persist the binding.

#### REQ-252 — Sign auto-refresh on state change

**Event-driven.** WHEN a stall's owner, price, or remaining-rent state changes THE SYSTEM SHALL re-render every linked sign for that stall within one tick.

#### REQ-253 — Sign destruction tracking

**Event-driven.** WHEN a linked purchase sign is broken THE SYSTEM SHALL remove the persisted binding and emit a Bukkit event so other plugins can react.

### Sell offers

#### REQ-260 — Owner-listed sell offers

**Event-driven.** WHEN a stall owner executes `/em stall offer <price>` THE SYSTEM SHALL create a public offer to transfer ownership of the stall to any buyer who pays the listed price plus the configured tax percentage.

#### REQ-261 — Offer acceptance

**Event-driven.** WHEN a player executes `/em stall buy <stall>` against a stall with an open offer THE SYSTEM SHALL withdraw `price * (1 + tax)` from the buyer, deposit `price` to the seller, deposit `price * tax` to the system sink (or configured account), reassign stall ownership, and close the offer atomically.

#### REQ-262 — Offer cancellation

**Event-driven.** WHEN the owning seller executes `/em stall offer cancel` THE SYSTEM SHALL close the open offer without transferring ownership.

#### REQ-263 — Offer mutual exclusion with auction

**Unwanted.** IF a stall has an open auction THE SYSTEM SHALL reject any attempt to create a sell offer on it, and vice versa.

#### REQ-264 — Offer tax routing

**Ubiquitous.** THE SYSTEM SHALL apply the same `shop.taxPct` config value to offer transactions as to shop trades, and route the tax to the same destination configured for shop tax.

### Schematic-based reset

#### REQ-270 — Stall schematic snapshot on claim

**Event-driven.** WHEN a stall transitions from `UNOWNED` to any `OWNED`/`AUCTIONING`/`RENTED` state for the first time THE SYSTEM SHALL save a WorldEdit schematic of the stall's WorldGuard region to `plugins/EnthusiaMarket/schematics/<stallId>.schem` before ownership is finalised.

#### REQ-271 — Schematic restore on unclaim

**Event-driven.** WHEN a stall transitions back to `UNOWNED` (eviction, owner-sell, lease expiry, admin reset) THE SYSTEM SHALL paste the stored schematic over the stall region, restoring the original geometry before the stall is marked available.

#### REQ-272 — WorldEdit/FAWE compatibility

**Ubiquitous.** THE SYSTEM SHALL use FastAsyncWorldEdit's API when the `FastAsyncWorldEdit` plugin is loaded and fall back to vanilla WorldEdit otherwise, performing pastes asynchronously when FAWE is available.

#### REQ-273 — Snapshot disabled fallback

**Optional.** THE SYSTEM SHALL allow operators to disable schematic snapshots via `schematics.enabled: false`, in which case stall transitions occur without geometry capture or restore.

#### REQ-274 — Snapshot failure handling

**Unwanted.** IF a snapshot capture fails THE SYSTEM SHALL log the failure, abort the ownership transition, refund any economy charge incurred during the attempt, and emit a Bukkit event so operators can be notified.

---

## Post-release backlog (DRAFT — not in current release)

#### REQ-280 — Emergency auction on grace expiry (DRAFT, post-release)

**Status:** DRAFT — captured 2026-06-01, deferred from the release. Refines REQ-004.

**Event-driven.** WHEN a stall's grace period for unpaid rent expires THE SYSTEM SHALL,
instead of evicting the stall directly to UNOWNED, transition it to `EMERGENCY_AUCTIONING`
and open a system auction for its ownership. WHEN that auction settles with a high bidder
THE SYSTEM SHALL award the stall to the bidder; WHEN it closes with no bids THE SYSTEM SHALL
return the stall to UNOWNED.

**Notes / open design questions (resolve in brainstorming before building):**
- Reset timing: the geometry snapshot restore (REQ-271) should fire **when the emergency
  auction is created** (the defaulter's build is wiped immediately and the stall is auctioned
  clean) — confirmed intent 2026-06-01. Confirm whether a no-bid close needs a second reset.
- The `EMERGENCY_AUCTIONING` and `RE_AUCTIONING` `StallState` enum values already exist and
  are handled defensively in sign rendering / buyout rejection / rg-resync, but **nothing
  currently transitions a stall into them** — this REQ wires the missing transition.
- Current release behaviour (REQ-004): grace expiry evicts directly to UNOWNED + immediate
  schematic restore in `RentCollectionService.processStall`. REQ-280 supersedes that path.
- Distinguish `RE_AUCTIONING` (re-auction after a normal owner relinquish?) from
  `EMERGENCY_AUCTIONING` (forced, non-payment) when specced.

---

### REQ-289 — Unified shop creation GUI

**Event-driven.** WHEN a player places a wall sign on a container inside a stall they own or rent THE SYSTEM SHALL scan the container for the sellable item, open a creation GUI that collects: trade direction (SELL/BUY/TRADE), per-trade amount, and cost configuration (Vault currency amount OR barter item type+amount from the player's hand), and write the sign text only after the player confirms in the GUI.

**Note:** Supersedes REQ-012 §1 (which said "open a creation GUI… as a buy or sell endpoint" but the GUI never offered the choice). The underlying stall/container/auth checks from REQ-012 §2+ are unchanged.

### REQ-290 — Normalize shop sign text parsing

**Ubiquitous.** THE SYSTEM SHALL parse the direction token on shop sign line 1 case-insensitively (accepting `[buy]`, `[BUY]`, `[Buy]` as equivalent) and render the sign using readable direction text rather than the raw enum name.

*Supersedes REQ-005 (sign-text parsing created the shop directly; the new flow scans the container and opens the REQ-289 GUI with the detected item).*

### REQ-291 — PurchaseMenu shows full shop context

**Ubiquitous.** THE SYSTEM SHALL render the trade GUI with: the sell item icon + per-trade amount, the cost item/currency icon + amount, a direction label ("Buying from shop"/"Selling to shop"/"Trading"), the remaining trades-available from live container stock, and the shop owner's name.

### REQ-292 — OwnedShopsMenu shows shop status at a glance

**Ubiquitous.** THE SYSTEM SHALL display each owned shop's direction label, stock count, and frozen status in its icon lore within the owned-shops listing.

### REQ-293 — ShopEditMenu shows stock count

**Ubiquitous.** THE SYSTEM SHALL display the shop's current container stock count and direction in the edit GUI.

### REQ-294 — SearchResultsMenu shows direction

**Ubiquitous.** THE SYSTEM SHALL include the shop's trade direction in each search result's lore.

### REQ-295 — Normalize GUI text styling

**Ubiquitous.** THE SYSTEM SHALL render all menu item names and lore in normal-weight, non-italic text. Color SHALL be reserved for semantic categories: green for confirm/action/create, red for danger/delete/cancel, gold for currency/price, white for neutral item info, gray for secondary labels, aqua for navigation, yellow for warnings, and light-purple for barter/TRADE indicators. Bold or italic styling SHALL NOT be used in menu text.

### REQ-296 — Player-facing wiki site

**Ubiquitous.** THE SYSTEM SHALL provide a static documentation site at a stable public URL built with mkdocs-material from markdown source under `wiki/docs/`, organised into Getting Started, Players, Admins, and Developers sections matching the layout of the LumaGuilds wiki.

### REQ-297 — Wiki auto-deployment on merge

**Event-driven.** WHEN commits are pushed to the main branch that touch `wiki/**`, `mkdocs.yml`, or the deploy workflow THE SYSTEM SHALL build the mkdocs site with `--strict` and deploy it to GitHub Pages via the official `actions/deploy-pages` action.

### REQ-298 — Wiki quality enforcement

**Event-driven.** WHEN a pull request touches `wiki/**` THE SYSTEM SHALL run in CI: frontmatter validation, help-topic parity check, markdown lint, and a strict mkdocs build — blocking merge on any failure.

### REQ-299 — Sign item display name with custom-name support

**Ubiquitous.** THE SYSTEM SHALL display the traded item's custom display name (from an anvil rename) on shop signs when one exists, preserving its color formatting, and fall back to the Material name when no custom name is set. Item names longer than 14 characters SHALL be truncated to 14 characters followed by an ellipsis ("…") in plain text while preserving the original Component style (color, decorations).

### REQ-300 — Item data component preservation through serialization

**Ubiquitous.** THE SYSTEM SHALL preserve all item data components (including modern Paper 1.21+ component types such as `minecraft:ominous`, `minecraft:item_model`, custom data, enchantments, and display properties) through the full serialize → store → deserialize pipeline without loss or alteration.

### REQ-301 — Trade delivers actual container items

**Unwanted.** IF a container trade inventory operation accepts or removes only part of a stack, including when the inventory resizes the input argument, THEN THE SYSTEM SHALL calculate the delivered and recovered quantities from the original request and reported remainder. Compensation SHALL preserve actual item metadata, restore only undelivered or recovered stock, and report incomplete recovery instead of claiming success.

**Unwanted.** IF a trade delivers items to a player (SELL direction or barter) THEN THE SYSTEM SHALL deliver items cloned from the actual container inventory rather than from the deserialized serialization template.

### REQ-302 — Shop freeze follows every stall-state transition out of penalty

**Event-driven.** WHEN a stall transitions into OWNED or UNOWNED from any state other than OWNED THE SYSTEM SHALL unfreeze all shops bound to that stall.

**Note:** Closes the audit finding L-1 (2026-08-01, PR #186 audit): `ShopFreezeStateListener.shouldUnfreeze` previously matched only `GRACE` / `EMERGENCY_AUCTIONING` / `UNOWNED` as source states, so a stall reaching AUCTIONING or RE_AUCTIONING while carrying frozen shops (admin force-auction of a GRACE stall) and then settling (→OWNED) or reverting (→UNOWNED) kept its shops frozen forever. The predicate must be source-agnostic: any non-OWNED source landing on OWNED/UNOWNED unfreezes. OWNED→OWNED stays excluded so a manual `/shop edit` freeze is not clobbered by a rent-extension re-fire.

### REQ-303 — Freeze activation self-heals a missing state row

**Unwanted.** IF the `maintenance_freeze` row does not exist WHEN a freeze is activated THEN THE SYSTEM SHALL create it so the freeze state persists across restarts.

**Note:** Closes the audit finding L-2 (2026-08-01, PR #186 audit): `MaintenanceFreezeRepositorySql.begin()` runs `UPDATE ... WHERE id = 1` and ignores the affected-row count. If the V026 seed row is ever deleted, begin() silently succeeds, the in-memory cache reports frozen, but the DB row is absent — the freeze is lost on restart with no warning. The fix is portable (SQLite + MariaDB): UPDATE first, INSERT when zero rows matched.

### REQ-304 — Player transactions stay live during a maintenance freeze

**State-driven.** WHILE a maintenance freeze is active THE SYSTEM SHALL continue to accept rent payments and stall buyouts, applying the unfreeze timer shift to their newly-set rent deadlines.

**Note:** Codifies the design decision behind audit finding M-2 (2026-08-01, PR #186 audit): buyout (`StallBuyoutService`) and rent payment (`StallRentExtensionService.extend`) are deliberately NOT gated by `MaintenanceFreezeService` — the PR's sign-refresh doc already promises rent payments stay live. The consequence is that a transaction performed during the freeze window receives the interval credit AND the unfreeze shift (player-favorable, admin-gated). This REQ makes that a documented contract rather than an accident.

### REQ-305 — No potion effects inside market regions

**Event-driven.** WHEN a splash potion, lingering potion, area-effect cloud, or tipped arrow would apply a potion effect to an entity located inside a market region THE SYSTEM SHALL cancel the effect application.

**Event-driven.** WHEN a splash or lingering potion breaks inside a market region THE SYSTEM SHALL cancel the break so no area-effect cloud is created there.

**Notes (2026-08-02, critical exploit report):** Players stack potion effects in stalls — MC 1.21 applies splash/cloud effects additively, so repeated splashes (or a lingering cloud re-applying each tick) inside a stall stack durations without bound (observed: Resistance IV with a ~52-day duration in a stall). The WorldGuard `POTION_SPLASH: DENY` flag in `WorldGuardRegionProvisioner.applyFlags()` is insufficient on two counts: (a) it is stamped only at provision/resync time, so existing production regions never received it; (b) even when present, WG's flag cancels only the thrown `PotionSplashEvent` — it does not gate lingering clouds (`AreaEffectCloudApplyEvent`), clouds drifting in from outside, or tipped arrows (`EntityPotionEffectEvent` cause `ARROW`). This REQ enforces the invariant at runtime for **every** stall region regardless of flag state: an entity inside a market region must never receive a potion effect from any splash/cloud/arrow source.

### Staff moderation provider

#### REQ-306 — Versioned moderation service

**Ubiquitous.** THE SYSTEM SHALL publish a supported versioned Bukkit service for bounded stall lookup, acquisition-blacklist state, durable moderation operations, and recovery without exposing infrastructure or Bukkit implementation types in its API models.

#### REQ-307 — Durable compliance preparation

**Event-driven.** WHEN an authorized caller prepares a case-linked stall operation with a unique operation ID THE SYSTEM SHALL atomically reserve the stall, snapshot its ownership and shop freeze state, freeze its shops, apply the requested acquisition blacklist, and return the same result for an exact retry.

#### REQ-308 — Human-reviewed confiscation hold

**Event-driven.** WHEN an authorized human reviewer confirms a prepared operation against its exact snapshot checksum THE SYSTEM SHALL remove ownership into a non-acquirable moderation hold while preserving stall contents and recovery state, and SHALL NOT perform that transition solely because the review deadline elapsed.

#### REQ-309 — Exact moderation restoration

**Event-driven.** WHEN an authorized caller restores a held operation against its exact current checksum THE SYSTEM SHALL restore the prior owner, stall state, members, timing fields, shop freeze states, and provider-owned blacklist state exactly once before releasing the reservation.

#### REQ-310 — Acquisition and listing fencing

**State-driven.** WHILE a player has an active acquisition blacklist or a stall has a live moderation reservation THE SYSTEM SHALL reject new buyout, offer transfer, auction award, and conflicting shop-management mutations before money, ownership, or items change.

#### REQ-311 — Restart-safe conflict handling

**Unwanted.** IF a process stops, a request is duplicated, provider state changes unexpectedly, or a recovery checksum does not match THEN THE SYSTEM SHALL preserve the durable reservation, return a bounded conflict or quarantine result, and SHALL NOT guess, overwrite newer state, or double-apply ownership changes.

#### REQ-312 — Moderation bounds and privacy

**Ubiquitous.** THE SYSTEM SHALL bound operation identifiers, case identifiers, stall identifiers, result detail, list sizes, executor queues, and recovery retention while excluding credentials, player inventory contents, and production evidence from provider results and logs.

#### REQ-313 — Moderation service lifecycle

**Event-driven.** WHEN the plugin enables or disables THE SYSTEM SHALL register or unregister exactly one moderation service, start or stop its bounded workers, reject new work during shutdown, and preserve every uncompleted operation durably for retry after restart.

### Ownership integrity hardening — 26.2

#### REQ-314 — Active ownership counting

**State-driven.** WHILE enforcing a player's stall ownership limit THE SYSTEM SHALL count only SOLO stalls in `OWNED` or `GRACE` whose current owner matches that player and SHALL exclude `UNOWNED`, `AUCTIONING`, `RE_AUCTIONING`, `EMERGENCY_AUCTIONING`, and `MODERATION_HOLD`.

#### REQ-315 — New ownership clears delegated members

**Event-driven.** WHEN a stall is awarded to a different owner THE SYSTEM SHALL clear the previous ownership context's delegated stall-member set before the new owner becomes authoritative.

#### REQ-316 — Ownership transfer removes prior non-admin shops

**Event-driven.** WHEN ownership of a stall transfers to a different player or guild THE SYSTEM SHALL remove non-admin shops bound to the previous ownership context before the new owner can manage or trade in the stall while preserving explicitly administrative shops.

#### REQ-317 — Every ownership award replaces region access

**Event-driven.** WHEN an ownership award or direct sale succeeds THE SYSTEM SHALL synchronize the stall's WorldGuard access through `RegionMemberSync` so the previous ownership context retains no owner or member access and the new ownership context receives only its intended access.

#### REQ-318 — Canonical release to UNOWNED

**Event-driven.** WHEN a stall returns to `UNOWNED` outside a moderation restoration THE SYSTEM SHALL clear owner identity, owner-since time, winning bid, delegated members, next-rent deadline, previous-owner non-admin shops, and WorldGuard access before the stall becomes acquirable again.

#### REQ-319 — Emergency auctions forfeit active ownership cleanly

**Event-driven.** WHEN grace expiry creates an `EMERGENCY_AUCTIONING` stall THE SYSTEM SHALL remove the defaulter's delegated access and non-admin shops, restore the stall schematic when enabled, stop treating the stall as actively owned, and retain former-owner identity only where required for settlement provenance or recovery.

**Note:** This promotes and supersedes the cleanup intent recorded in draft REQ-280: emergency-auction stalls are auctioned clean rather than transferring the defaulter's live shop configuration to the winner.

#### REQ-320 — Ownership hardening preserves moderation semantics

**State-driven.** WHILE a stall has a live moderation reservation or is in `MODERATION_HOLD` THE SYSTEM SHALL preserve the snapshots, shop-freeze state, optimistic revision fencing, recovery data, and provider-owned locks required by REQ-306 through REQ-313 and SHALL reject generic ownership cleanup that would invalidate exact restoration.

#### REQ-321 — Legacy ownership reconciliation is conservative and idempotent

**Event-driven.** WHEN the 26.2 ownership-integrity reconciliation runs THE SYSTEM SHALL repair only ownership, shop, member, and access records that can be proven stale from authoritative stall state, SHALL preserve guild, admin-shop, and moderation data when staleness is ambiguous, and SHALL produce the same result when safely repeated.

#### REQ-322 — Bulk administrative rent extension

**Event-driven.** WHEN an authorized administrator executes `/em rent extendall <duration>` THE SYSTEM SHALL add a positive duration to every actively held `OWNED` or `GRACE` stall without charging owners, SHALL leave unowned, auction, and moderation states unchanged, and SHALL report updated, recovered-from-grace, skipped, and failed counts.

---

## Storage notification resilience

IDs 323–344 are reserved by the pending correctness, companion and search PRs.

### REQ-345 — Join notification thread boundary

**Event-driven.** WHEN a player joins THE SYSTEM SHALL read missed-sale history outside the server thread and deliver the summary only to the same still-connected player session.

### REQ-346 — Snapshot acknowledgement

**Event-driven.** WHEN a missed-sale summary is delivered THE SYSTEM SHALL acknowledge only records up to its captured row watermark while preserving later unread sales.

### REQ-347 — Recoverable notification failures

**Unwanted.** IF notification storage fails or its bounded queue rejects work THE SYSTEM SHALL preserve unread history without performing storage work on the join caller.

### REQ-348 — Completed trade thread boundary

WHEN a completed shop trade reaches the history listener THE SYSTEM SHALL force an immutable local recovery record before returning and deliver SQL history on a dedicated worker without replaying game operations.

### REQ-349 — Replay-safe history delivery

WHEN a recovery record is retried THE SYSTEM SHALL atomically insert a durable receipt and history at most once, including retries after history pruning.

### REQ-350 — Interrupted history delivery

IF delivery or acknowledgement fails THE SYSTEM SHALL retain the recovery record; corrupt records SHALL be quarantined for review without blocking valid records.

## Acceptance

### REQ-340 — Guild stall read API

**Event-driven.** WHEN a current guild member requests their guild stalls through the versioned read API THE SYSTEM SHALL return current guild-owned stall state, stored rent terms, rent/grace deadlines and current member shop capabilities using the same authority as shop protection, SHALL reject non-member or unavailable membership reads, and SHALL perform no ownership, balance, region or permission mutations.

### REQ-341 — Safe asynchronous stall presentation

**Ubiquitous.** THE SYSTEM SHALL perform stall persistence reads outside the server thread, SHALL resolve region coordinates on the server thread, and SHALL return failed reads as unavailable rather than report that a guild has no stalls.

### REQ-100 — Smoke test on MockBukkit

**Event-driven.** WHEN the plugin is loaded into MockBukkit with default config THE SYSTEM SHALL enable without throwing and register the `enthusiamarket` command.

### REQ-101 — Konsist layer enforcement

**Ubiquitous.** THE SYSTEM SHALL pass the Konsist architecture test asserting domain has no outward dependencies and application depends only on domain.

---

## Search filtering follow-up (2026-10-07)

REQ-323 through REQ-342 are reserved by existing pending Market work, including #197 and the guild API/XP branches; this independent main-based change uses REQ-343/344.

### REQ-343 — Shop direction search filters

**Event-driven.** WHEN a player searches with `/finditem` or `/shop search` THE SYSTEM SHALL offer ANY, SELL and BUY filters using the shop owner's direction, retain the selected filter across paging, sorting and stock changes, reset the page when the direction changes, and preserve existing visibility and trade permissions.

### REQ-344 — Generic shulker material search

**Event-driven.** WHEN a player searches for `shulker` or `shulker_box` THE SYSTEM SHALL match uncolored and every colored shulker box while preserving exact-color queries, nested-content matching, visibility gating and bounded traversal.

## Authoring rules

1. Every REQ has a single ID, a heading, and exactly one EARS-formatted sentence under a **pattern label** (Ubiquitous / Event-driven / State-driven / Unwanted / Optional).
2. Use `/spear:spec` to add or revise REQ entries — it runs the EARS validator (`plugins/spear/hooks/lib/ears.mjs`) and assigns the next free ID.
3. Never reuse an ID. When a requirement is obsolete, strike it through and note the deprecation date; do not renumber.

## Discord Market and guild-stall audit (2026-10-03)

### REQ-323 — Current guild authority

**State-driven.** WHILE a shop belongs to an active guild stall THE SYSTEM SHALL check current membership and the field-specific rank permission for every chest read, stock change, price edit, creation and deletion without granting a creator bypass.

### REQ-324 — Guild roster projection

**Event-driven.** WHEN guild membership changes THE SYSTEM SHALL replace the active guild stalls' WorldGuard rosters including empty rosters and offline members.

### REQ-325 — Guild sellback

**Event-driven.** WHEN an authorised member sells back a guild stall THE SYSTEM SHALL refund the owning guild bank and preserve ownership and projections when payment fails.

### REQ-326 — Guild auction provenance

**Event-driven.** WHEN a member bids for a guild THE SYSTEM SHALL persist its funding target, debit and refund that guild, revalidate membership and authority before settlement, and award the stall to that guild.

### REQ-327 — Submitted edit authority and signs

**Event-driven.** WHEN a Java or Bedrock shop edit is submitted THE SYSTEM SHALL recheck current field-specific authority and refresh all displayed sign fields even when stock is unchanged.

### REQ-328 — Spear creation

**Event-driven.** WHEN a sneaking player holding a spear emits a left-click air interaction aimed at an unregistered shop sign THE SYSTEM SHALL resolve the first target within six blocks and apply normal creation checks.

### REQ-329 — Creature container stock

**Ubiquitous.** THE SYSTEM SHALL ignore incidental creature identity and residence timers when matching bucketed animals and occupied hives while preserving variants, occupancy, custom metadata and actual delivered inventory items.

### REQ-330 — Visitor and hopper boundaries

**Ubiquitous.** THE SYSTEM SHALL permit public workstation use and written lectern-book reading while guarding book removal, decoration mutations, shop inventories and both halves of hopper-connected double chests.

### REQ-334 — Private custom-price chat input

**Event-driven.** WHEN a player with a pending Market price or bulk-quantity prompt sends chat THE SYSTEM SHALL cancel that message before legacy chat broadcasters process it and schedule the existing input handler on the server thread. The Paper-only chat path SHALL remain supported; a legacy-cancelled message SHALL NOT schedule a duplicate callback through the Paper event. Chat without a pending prompt SHALL retain normal broadcasting behavior.

## Guild-shop XP (REQ-342)

See [guild-shop-xp.md](guild-shop-xp.md) for policy, payment boundary, journal states and SPEAR evidence.

### REQ-335 — Sellback moderation reservation

**Unwanted.** IF a stall has an active moderation mutation lock when sellback is confirmed THEN THE SYSTEM SHALL reject sellback before ownership, refund, shop, offer, IP, region or schematic mutations.

## Expanded categories and explicit lookup

### REQ-377 - Category families

**Event-driven.** WHEN a player searches a supported Market category THE SYSTEM SHALL match its defined item materials and supported container contents, allow intentional category overlap, and retain opt-outs and direction/stock controls.

### REQ-378 - Explicit lookup and compatibility

**Event-driven.** WHEN a query uses `item:<material>` THE SYSTEM SHALL perform exact material lookup; WHEN a query uses `category:<name>` THE SYSTEM SHALL select only the defined category. Bare material/prefix searches and established aliases SHALL retain existing coverage, and ambiguous stone/flower aliases SHALL retain their category meaning.

### REQ-379 - Shared completion and entrypoints

**Event-driven.** WHEN a player completes either Market search command THE SYSTEM SHALL suggest category and explicit selector forms alongside ordinary item materials. Both entrypoints SHALL share matching/ticker interpretation and search-result direction-guide behavior.

Detailed taxonomy, proof and delivery boundaries: expanded-search-verification.md.

### REQ-380 — Search stock feedback

**Event-driven.** WHEN a Market item search has shops matching the selected direction but no entries visible under the default stock filter THE SYSTEM SHALL send localized feedback naming the query as not in stock without opening or replacing the player's inventory.

### REQ-409 — Guild policy notification text

WHEN a guild trade policy is set, embargoed or cleared, or a targeted player enters a guild stall, THE SYSTEM SHALL render the applicable localized notification with the relevant guild names and tariff instead of exposing an untranslated key. Existing locale overrides SHALL remain usable and missing entries SHALL fall back to bundled text. Policy enforcement, permissions and announcement cooldowns SHALL remain unchanged.

### REQ-381 — Private destination outline

WHEN a player selects a shop search result THE SYSTEM SHALL retain its existing private direction guide and highlight only that destination stall within a configurable distance, using its actual cuboid or polygon footprint and a bounded shop-height outline. The highlight SHALL be private, replace the prior destination and never load terrain or alter blocks/permissions. Missing or unsupported geometry SHALL preserve the direction guide without inventing a region boundary.

### REQ-382 — Configurable arrival and rendering

WHEN a player arrives THE SYSTEM SHALL stop direction particles and retain the private outline for a configurable bounded arrival period (default ten seconds). Cancellation, expiry, disconnect, death, world change and shutdown SHALL clear both. Operators SHALL configure outline enablement, distance, height, spacing, per-player particle limit, color, size and shop marker; existing global finder budgets and limits SHALL apply. Invalid settings SHALL be normalized safely; disabled outlines SHALL retain existing finder behavior.

### REQ-384 — Guild stock attribution

WHEN a currently authorized member manually adds provably identifiable guild-shop stock THE SYSTEM SHALL record the contributor, SHALL attribute completed SELL units FIFO, and SHALL mark existing, drifted, mixed, automated or shared same-item container stock unattributed. BUY trades SHALL NOT count as sales revenue. Taxes, rewards, ownership and payouts SHALL remain unchanged.

### REQ-385 — Read-only accounting reports

WHEN a current guild shop manager requests a stall report THE SYSTEM SHALL verify active guild ownership, membership and shop authority before query and disclosure, SHALL support all/today/inclusive date ranges, and SHALL label net stocked units and gross customer payment rather than profit. Reports and optional CSV SHALL explicitly use the top 100 contributor/material rows. CSV SHALL neutralize formula cells and remain server-local.

### REQ-383 — Durable ordered accounting observations

WHEN a captured accounting observation is appended successfully THE SYSTEM SHALL retain it through SQL delivery failure or restart, SHALL apply its immutable recording ID once in a transaction, and SHALL preserve stock lots and receipts after failed writes. Uncertain inventory provenance SHALL replace remaining attribution with unknown stock. Corrupt earlier pending records SHALL block later delivery rather than silently reorder attribution.

### REQ-386 — Private locator navigation

WHEN a player selects a shop result THE SYSTEM SHALL offer one private locator waypoint at the selected shop, using a configurable style and retaining the original stall icon colors with a white tint. With the supported packet adapter installed, the system SHALL allow only that recipient's active selected destination to be tracked and SHALL suppress all player and other tracking waypoints during both idle and active navigation. The system SHALL remove existing online-player markers when installing the filter, SHALL NOT change gamerules, attributes, permissions or world entities, and SHALL fall back to existing particles for unsupported clients or an unavailable packet adapter. Choosing a navigation mode alone SHALL NOT start guidance.

### REQ-387 — Navigation lifecycle and preferences

WHILE a shop guide is active THE SYSTEM SHALL show configurable localized stall, item and distance feedback, SHALL support locator, particles and both modes with a persistent per-player override, and SHALL retain existing outline/range/budget limits. Replacement, arrival, cancellation, timeout, world change, death, disconnect, disable and shutdown SHALL remove the owned waypoint. Missing or declined resource packs SHALL use a vanilla icon rather than a missing texture. Bedrock SHALL use particle guidance until its locator behavior is separately proven.

Command acceptance: WHEN an authorized player executes `/shop trail stop` THE SYSTEM SHALL invoke cancellation without requiring a mode or placeholder argument; `/shop trail mode <locator|particles|both|default>` SHALL retain preference handling without starting guidance. Both routes SHALL retain `enthusiamarket.shop.use` and player-only effects.

### REQ-388 — Routed and animated private guidance

WHEN a guide starts with valid connected configured walkway nodes near both endpoints THE SYSTEM SHALL follow the bounded shortest linked route. Missing, malformed or disconnected routes SHALL retain direct guidance without terrain/chunk loading. Animated pulses SHALL move toward the next route point. Operators SHALL configure LOW/NORMAL/HIGH particle intensity, pulse speed, route attachment radius and arrival sound. Existing mode preferences and global particle limits SHALL remain effective.

### REQ-389 — Private glowing destination

WHEN a destination is within reveal distance THE SYSTEM SHALL show a configurable glowing beam boundary and exact selected sign marker only to the searching player. Temporary displays SHALL be invisible by default before spawn, nonpersistent, noncolliding and bounded per recipient and globally. Replacement, cancellation, expiry, death, disconnect, world change, unloaded geometry and shutdown SHALL remove owned displays. Disabled or unavailable glow SHALL preserve private particle fallback. No blocks, other entities, permissions or ownership SHALL change. Arrival feedback SHALL occur even without region geometry.

## Ownership access recovery (bug-0406 follow-up)

**Event-driven (REQ-317/318/319/320/321).** WHEN startup, a subsequently loaded world, or an authorized region resync reconciles a stall THE SYSTEM SHALL replace active SOLO access with its current owner and delegated members, replace active guild access with its current guild roster, and clear access for vacant, forfeited emergency, and ownerless system-auction stalls. THE SYSTEM SHALL preserve seller-owned auction access and moderation holds or live reservations, without changing the database, shops, flags, or rent during automatic reconciliation. Missing regions/worlds SHALL be reported as failures rather than successful mutations.

**State-driven (REQ-319/320).** WHILE a stall is vacant, forfeited to an emergency auction, held for moderation, or durably reserved for moderation THE SYSTEM SHALL reject member mutations before granting external region access. WHEN member persistence is rejected THE SYSTEM SHALL grant no new WorldGuard membership. A retained former-owner identifier SHALL NOT grant management authority in vacant, forfeited or held states.

# Native management UI corrections (2026-10-30)

- **REQ-390** WHEN a player with shop-use permission runs `/shop delete`, Market SHALL open the existing owner-scoped deletion menu without requiring a mode argument; explicit `menu` and permission-gated `all` SHALL retain their behavior.
- **REQ-391** WHEN an open search menu changes its direction or stock filter to an empty result set, Market SHALL close the previous results inventory and send the corresponding localized no-match or out-of-stock feedback. A new empty command search SHALL preserve an unrelated open inventory.
- **REQ-392** WHEN the bulk-trust menu renders a shop, Market SHALL display localized Selected or Not selected text through the existing `sel` placeholder, and SHALL persist trust changes only after confirmation.

- **REQ-393** WHEN a player with shop-use permission runs `/shop trust <player>`, Market SHALL dispatch the existing owner-scoped trust menu without a mode argument. Explicit `menu` and `all` routes, player-name resolution, player-only restrictions and confirmation-only menu persistence SHALL retain their behavior.

## REQ-395 — Readable owner-shop status and availability

WHEN the owned-shop menu renders an entry, Market SHALL display its localized Active or Frozen status without component implementation text, preserving the configured status styling and outer status template. Normal SELL/TRADE entries SHALL show complete stocked trades; admin entries SHALL show localized Unlimited stock; non-admin BUY entries SHALL explain that capacity and funds are checked when trading rather than exposing an internal unlimited sentinel or promising affordability. This presentation SHALL NOT change stock, prices, permissions, pagination or transaction eligibility.

## REQ-397 — Auction stall bounds

WHEN Market displays an auction listing, it SHALL show the stall region's inclusive bounding-box width, length and height in blocks and the bounding-box volume. WHEN bounds are missing, invalid or volume overflows, it SHALL display size unavailable instead of fabricated values. Bounding volume SHALL NOT be described as guaranteed empty or usable space. Resolving the region SHALL use the main thread; auction bidding, ownership, sorting and permissions SHALL remain unchanged.

## REQ-396 — Accurate finder results for buying and selling

WHEN the finder displays mixed shop directions, Market SHALL use a neutral localized results title. WHEN a non-admin BUY shop appears, Market SHALL identify it as a buying shop and state that capacity and funds are checked when trading, without promising stock or unlimited trades. Admin shops SHALL retain their unlimited stock label and SELL/TRADE shops SHALL retain their finite complete-trade stock labels and stock status. Existing search, sort, filter, navigation and transaction behavior SHALL remain unchanged. New locale keys SHALL permit customization without overwriting existing locale files.

## REQ-398 - Guild shop bank counterparty

**Event-driven.** WHEN Market records a guild shop payment or its reversal THE SYSTEM SHALL preserve system-bank settlement and include the sale-time buyer or seller name in the bank transaction description when that name is safe to display.

**Unwanted.** IF a name is unsafe or unavailable THEN THE SYSTEM SHALL omit the name without changing payment behavior or exposing a raw identifier. Existing records and automatic non-shop operations remain unchanged.

## REQ-399 - Guild stall cap with prestige bonus

**Event-driven.** WHEN a player buys a stall or bids on an auction for their guild THE SYSTEM SHALL refuse it before any charge if the guild already owns or holds in grace at least `guildStallLimit` (default 1) stalls plus the extra stalls LumaGuilds grants (1 at Prestige III by default), and SHALL re-check the cap when the auction settles, refunding the guild if it is over.

**Unwanted.** IF LumaGuilds is absent, older, or fails to answer THEN THE SYSTEM SHALL treat the bonus as 0. Stalls a guild already owns above the cap SHALL never be removed; `-1` keeps guild stalls unlimited and the limit-bypass permission skips the cap.

### REQ-400

**Event-driven.** WHEN EnthusiaMarket enables and a LumaGuilds build with `net.lumalyte.lg.api.GuildShopLookup` is loaded THE SYSTEM SHALL register that service, answering whether a guild owns at least one stall in the OWNED or GRACE state; IF the API is missing THEN THE SYSTEM SHALL register nothing and keep running.

## REQ-401 — Guild auction limits

**Event-driven.** WHEN a guild submits a stall bid THE SYSTEM SHALL reject it before charging if the guild is already the high bidder on a different open auction, including one awaiting settlement. The check SHALL use the guild ID and preserve the existing IP checks.

**Event-driven.** WHEN a guild bids in a staff-designated opening round THE SYSTEM SHALL reject it if that guild has already won a stall in the round. At settlement the system SHALL recheck the rule, refund an ineligible winner, and record a successful win in the same transaction as the stall award. The record SHALL survive restart, transfer and surrender.

### REQ-409 — Guild policy notification text

WHEN a guild trade policy is set, embargoed or cleared, or a targeted player enters a guild stall, THE SYSTEM SHALL render the applicable localized notification with the relevant guild names and tariff. Missing locale entries SHALL fall back to bundled text while preserving configured overrides.

### REQ-396 — Accurate finder results for buying and selling

WHEN the finder shows a non-admin BUY shop, Market SHALL identify it as a buying shop and state that capacity and funds are checked when trading. Mixed directions SHALL use a neutral results title.

### Stall of the Week

WHEN an eligible solo sale's stall owner has no name in Paper's current lookup THE SYSTEM SHALL use a safe last-known name from the server profile cache with the same owner UUID, if available. IF neither source yields an unambiguous name THEN THE SYSTEM SHALL preserve the trade and flag the missing attribution.

WHEN PlaceholderAPI is available THE SYSTEM SHALL expose the last closed New York week's official website result without performing network I/O on placeholder resolution.

IF the website reports incomplete coverage or cannot supply the current award response THEN THE SYSTEM SHALL show the applicable pending or unavailable status.

WHEN the sales exporter runs behind a managed HTTPS proxy THE SYSTEM SHALL allow an explicit IPv4 wildcard bind while retaining loopback as the default and requiring the Market bearer on every request.

## Shop quotes and guild build access

When a customer confirms a shop offer, Market must compare it with the stored listing and the customer's current tariff. A changed or deleted listing requires reopening the shop. Stock changes alone may leave the offer valid. A bulk confirmation requires the full selected quantity. Java and Bedrock must quote the same rounded currency total used at settlement.

Creating a guild shop requires current membership, the owning guild's stock-management permission and stall stock access. The sign and linked container must belong to the same stall. Breaking a guild shop requires the current guild permission. Multi-block placement must pass the build check at every affected position. Staff overrides remain subject to the existing server protections.

## Polygonal stall measurement

When a stall has a simple WorldGuard polygon with one inclusive height range, auction volume and volume-based rent shall count each claimed block column through that height. Auction dimensions remain the outer spans. Floor material, furniture and free air do not affect the count. Explicit importer minimum bids and previously saved rent terms remain in force until separately changed.

## Stall command completion

When a player completes a registered stall argument, Market shall suggest current matching stall IDs. Management and guild report commands shall use their corresponding authority checks. When a command accepts a bounded choice or a formatted value, Market shall offer matching values or valid examples. Requesting suggestions shall leave command and auction state untouched.

## Player stall finder

When a player browses the market or selects a registered public stall, Market shall list selectable stalls in pages and guide only the requesting player to the selected region, including empty stalls. Held stalls shall be excluded. The existing finder settings, cancellation and lifetime shall apply.

WHEN a personal or guild stall tenancy ends, THE SYSTEM SHALL remove its owner-managed visitor settings, including its blacklist and blocked effects. During rent grace or a failed sellback that restores the tenancy, THE SYSTEM SHALL retain those settings.

## REQ-410 — In-game irregular stall region editor

**Event-driven.** WHEN an authorized operator starts `/em region edit <stallId>` THE SYSTEM SHALL let the operator mark one or more horizontal polygons by clicking solid floor blocks in the configured Market world, undo points on the active floor, add or remove floor outlines, set the shared inclusive top Y bound, and privately preview the combined interior in game before saving. Each polygon SHALL begin one block above its own marked floor and contribute air blocks up to the shared top, allowing upper floor outlines to extend beyond lower outlines.

**Unwanted.** IF the target ID does not match the configured stall prefix, any individual outline is degenerate, self-intersecting, exceeds its point or floor limit, crosses worlds or contains corners at different heights, the shared top is not above every floor, or any selected air block is outside the Market parent region THEN THE SYSTEM SHALL refuse to save and leave WorldGuard unchanged. Saving SHALL require an explicit confirmation after the latest preview; edits invalidate that preview. Replacing geometry SHALL preserve existing WorldGuard owners, members, flags, priority and parent. A newly created region SHALL use the configured Market parent and standard Market flags. Editing SHALL not alter blocks or register/import the stall into Market storage automatically.

## REQ-411 — Air-volume stall boundaries

**Event-driven.** WHEN an authorized operator previews or saves an edited stall boundary, THE SYSTEM SHALL represent every air block inside the marked stall footprint up to the selected maximum height, following the stall's actual roof and interior shape. Solid building blocks SHALL remain outside the usable boundary. WorldGuard component regions SHALL behave as one logical Market stall for ownership, guild membership, protection, lookup, import, and sellback restore clipping.

**Unwanted.** IF any part of the selected air volume is outside the Market parent, cannot be represented within configured WorldGuard limits, or cannot be saved atomically, THEN THE SYSTEM SHALL leave the existing logical stall and its access unchanged. The private preview SHALL outline the actual air volume, not a bounding prism, and confirmation SHALL remain required after each edit.

## REQ-412 — Optional Floodgate menu detection

**Event-driven.** WHEN a player opens a Market menu and the optional Floodgate API is absent or fails to link, THE SYSTEM SHALL treat the player as a Java client and open the existing Java menu without failing the interaction. WHEN Floodgate is available, existing Bedrock detection and Cumulus menu routing SHALL remain unchanged.

## REQ-413 — Multi-floor stall interior selection

**Event-driven.** WHEN a staff member adds floor outlines to a stall draft, THE SYSTEM SHALL retain each outline's independent floor height and horizontal polygon, scan air above each floor to the shared top height, deduplicate overlapping selected blocks, and preview and save their union as one logical stall in one confirmation.

**Unwanted.** IF any floor outline is incomplete or invalid, the shared top does not clear every floor, the combined volume exceeds safety limits, or any component falls outside the Market parent, THEN THE SYSTEM SHALL reject preview/confirmation without changing existing WorldGuard state.
## REQ-414 — Hanging purchase signs

**Event-driven.** WHEN a player right-clicks a registered purchase sign made from any supported sign material, including ceiling or wall hanging signs, THE SYSTEM SHALL route the interaction through the same purchase, rent extension, auction, or moderation flow as a standing or wall sign. WHEN an authorized player breaks a registered hanging purchase sign, THE SYSTEM SHALL remove its registration and fire the existing broken-sign event.

**Unwanted.** IF a sign is not registered as a purchase sign, THEN THE SYSTEM SHALL preserve normal sign interaction and breaking behavior.

### REQ-420 — Atomic complete purchase-price import

WHEN an authorized operator imports a CSV purchase-price sheet THE SYSTEM SHALL validate that it contains one positive whole Raw Gold price for every registered stall and no unknown or duplicate stall IDs, SHALL update every purchase sign bound to those stalls in one database transaction, SHALL reject incomplete or invalid sheets without partial changes, and SHALL redraw signs in loaded chunks after commit. This operation SHALL NOT open auctions; the imported prices SHALL remain available as the minimum starting bids supplied to later auction imports.

## REQ-421 - Acquisition-price daily rent (superseded by REQ-426)

**Historical requirement.** WHEN a stall is owned, THE SYSTEM SHALL use the exact amount paid to acquire that stall as its rent per day and per renewal period. The purchase sign, player and guild stall summaries, login warnings, rent renewal charge, rent enforcement, and sellback proration SHALL use the same amount. Stalls with no paid acquisition price SHALL remain rent-free. Existing formula and flat rent fields SHALL remain readable for stored-data compatibility but SHALL NOT change an owned stall's acquisition-price rent.

## REQ-422 - Resource-pack-aware locator fallback

WHEN a client reports a successfully loaded server pack, THE SYSTEM SHALL permit the configured locator artwork even when Bukkit's latest-pack flag is false. THE SYSTEM SHALL observe configuration and play packet phases without cancelling or modifying pack traffic. Pending, declined, failed, replaced and removed packs SHALL NOT grant availability; an unrelated pack result SHALL NOT erase another loaded pack. Disconnect and shutdown SHALL clear session state. Unobserved sessions SHALL retain Bukkit's existing fallback behavior. This observes client-reported load state; operators remain responsible for installing the locator artwork in their server pack.

## REQ-423 - Capitalized search category suggestions

WHEN a player completes a search term in /finditem or /shop search, THE SYSTEM SHALL present each category with capitalized words (Stone, Storage, Shulker, Ore_Blocks), including explicit category selectors, while preserving case-insensitive matching and parsing, canonical category keys and material enum suggestions.

## Auction recovery and batch price floors

WHEN rent recovery inspects an emergency stall THE SYSTEM SHALL retain it while any auction is OPEN, including an expired auction awaiting settlement. WHEN a terminal auction outcome releases a system stall THE SYSTEM SHALL commit the release, auction state, and any refund obligation in one database transaction. IF that transaction fails THE SYSTEM SHALL retain the previous state for retry.

WHEN a sized batch opens an auction THE SYSTEM SHALL use the greater of the supplied minimum and the highest registered purchase-sign price for that stall. A stall without a registered sign uses the supplied minimum. The unsized command retains its uniform opening bid. Batch listing SHALL commit each stall state and auction together.

## REQ-424 - Organized stall access menu

WHEN a stall manager opens the stall access menu THE SYSTEM SHALL keep the section's content in the top five rows and a fixed footer in the bottom row: section tabs for Visitor access, Potion effects, Blocked players and Allied guilds (the open one highlighted), a page number and previous/next arrows only when the section has more than one page, and a Back to allied guilds button on a single guild's page. On the Visitor access and allied-guild pages each setting SHALL sit in a fixed group (getting in and trading; doors, buttons and levers; workstations; potions or stock and prices) with its Allowed/Blocked state shown directly below it, and clicking either SHALL flip it. Allowed potion effects SHALL show as a potion in the effect's colour and blocked ones as an empty bottle. Empty Blocked players and Allied guilds pages SHALL say so. Every click keeps the existing ownership, rank and revision checks.

## REQ-425 - Visible shop item names

WHEN a shop sign is written or refreshed THE SYSTEM SHALL show a readable item label beside the quantity, including for out-of-stock shops. IF the custom display name has no usable text THE SYSTEM SHALL use the shop's saved item material. THE SYSTEM SHALL fit the label to the available sign line while retaining fitting custom names and the existing price and stock lines.

## REQ-426 - Stall base rent

WHEN a player or guild wins a stall auction THE SYSTEM SHALL charge the winning bid for the acquisition and use the stall's registered base price for recurring rent. IF there is no registered price, THE SYSTEM SHALL use the saved stall base rate or the auction's opening bid. Direct sign purchases set the rate from the sign price. Private transfers SHALL retain the existing rate. Owned signs, warnings and renewal charges SHALL use the same stored rate.

WHEN upgrading existing stalls THE SYSTEM SHALL recover the rate from a registered sign price or matching closed auction, with a saved flat rate as fallback. IF a paid stall has no recoverable rate, THE SYSTEM SHALL use zero until a valid rate is established. The upgrade SHALL preserve acquisition amounts, ownership, due dates and payment history. Sellback SHALL use the recorded charges for unused future periods paid during the current tenancy when coverage receipts are available.

## REQ-427 - Readable Market time messages

WHEN Market displays an absolute rent, auction, maintenance or website-sync timestamp in chat THE SYSTEM SHALL display a month name, date, time and time zone. WHEN it echoes a parsed auction or bulk extension duration THE SYSTEM SHALL use named units. Command input and integration timestamps retain their existing formats.

## REQ-428 - Batch auction notices and stall-name bidding

WHEN a staff batch opens one or more auctions THE SYSTEM SHALL broadcast one message with the actual count, resolved duration and /em auctions as the bid entry point. Empty, invalid or preview-only batches SHALL NOT broadcast. Player bid suggestions and live sign hints SHALL use open stall names while continuing to accept existing auction IDs. Sellback warnings SHALL ask players to remove their belongings without claiming restoration is unimplemented.


## REQ-431 - Shop creation in subdivided stalls

WHEN a player creates a shop by filling in a wall sign or using the shop setup menu inside a subdivided stall THE SYSTEM SHALL resolve the applicable air region to its registered stall before applying the existing creation checks. THE SYSTEM SHALL require the sign and container to resolve to the same stall in both creation paths, including menu confirmation.


## REQ-433 - Guild bidding by personal stall owners

IF a player holds a personal stall tenancy THE SYSTEM SHALL reject a guild-funded bid by that player before moving funds. IF the nominated bidder gains a personal tenancy before settlement THE SYSTEM SHALL use the existing close-and-refund path for that guild bid. Other eligible guild members SHALL be able to bid under existing guild limits and permissions. Personal bids retain their existing rules.

## REQ-430 - Stall ownership conversion

WHEN the personal owner with guild shop management permission confirms a conversion THE SYSTEM SHALL transfer the stall to their own guild. WHEN the owning guild's leader confirms a conversion THE SYSTEM SHALL transfer it to that leader personally. THE SYSTEM SHALL preserve shop identity, stock, prices, paid-through time and rent rate, update stall and shop authority together, and enforce destination limits and existing moderation. IF the stall has an open sale, unsettled auction, an incompatible barter shop or a successful conversion in the last 24 hours THE SYSTEM SHALL reject the conversion without changing ownership. WHEN a converted tenancy is sold back THE SYSTEM SHALL queue refunds for unused paid periods to the recorded payers as part of the same operation that releases the stall. For periods predating dated receipts, use the existing rent estimate and the pre-conversion owner.


## REQ-432 - Editable stall floors

WHEN staff use `/em region editfloor <stallId>` and confirm the preview THE SYSTEM SHALL add or replace only the stall's marked floor region. The selected layer SHALL consist of exact-height, exposed floor blocks below that stall's existing interior. THE SYSTEM SHALL preserve the existing WorldGuard interior and ownership. IF a candidate floor would overlap a different stall, extend outside the Market parent, or expose two vertically adjacent blocks in a column THEN THE SYSTEM SHALL reject the save. Floor access SHALL follow the stall's build roster.

## REQ-429 - Guild-name bidding suggestions

WHEN a player completes the guild argument of /em bidguild THE SYSTEM SHALL suggest the names of eligible guilds and quote names that need it. Explicit guild IDs and the existing single-eligible-guild default SHALL remain accepted.

### Outbound Market sales delivery

When the outbound sales destination and its dedicated signing key are configured, Market shall send bounded HTTPS pages from the public sales archive. While the receiver generation differs from the producer generation, Market shall send no sale page. After an unsuccessful or ambiguous delivery, Market shall start the next attempt by reading the receiver's committed cursor for the same generation.

## REQ-434 - Staff stall inventory inspection

WHEN a Helper or player with Market inspection permission requests a chest or barrel inside a registered stall, Market shall show a read-only snapshot even if the stall has blacklisted that player. The coordinates must resolve to a loaded block belonging exclusively to that stall. Market shall record the inspector, stall and block location in the server log after the preview opens. Regular stall entry and container access follow the existing stall policy.

WHEN an active staff member or authorized Helper enables `/stallaccess inspectmode` and right-clicks a chest or barrel inside one registered stall, Market shall open and audit the read-only snapshot regardless of the held item. Click inspection shall be disabled until explicitly enabled and shall clear on logout. Helpers shall be able to inspect outside Staff Mode.

WHEN a player with an active Staff Mode session sneak-left-clicks a closed upright door or fence gate at a registered stall, Market shall move the player to a safe space directly across the doorway when ordinary teleport checks allow it. The passage shall leave the door state intact and shall reject stale or overlapping stall boundaries, unloaded destinations, and blocked landing spaces.

## REQ-435 - Staff Mode entry to blacklisted stalls

WHEN EnthusiaStaff confirms an active Staff Mode session for a player on the Market server, Market shall allow that player to walk or teleport into a stall with a current blacklist entry for them. The exception applies to entry only and expires with the Staff Mode session. Other entry restrictions and stall capabilities follow their existing policies.

## REQ-436 - Owner mob buckets

When an active stall owner empties a mob bucket into that stall's editable interior, Market shall allow the release by default. When a stall manager turns off Owner mob buckets in /stallaccess settings, Market shall block the release before the bucket is emptied. Guild stall releases require the existing guild stock-edit authority. Visitors, allies, and trusted personal stall members gain no bucket release permission.

Market shall preserve ordinary WorldGuard mob restrictions and existing stall entity caps. The WorldGuard exception shall apply only to a Paper BUCKET spawn paired with a permitted player interaction at the same spawn block and tick. When a waterlogged block sends water to an adjacent block, both destinations shall be authorized within the same editable stall before the bucket empties.

## Saved potion-only stock comparison

WHEN an outgoing potion-only listing is saved and reloaded, Market SHALL count and return otherwise matching potion-only boxes even if serialization left an explicit zero-damage component or an item carries an explicitly empty custom-data compound. This equivalence SHALL apply to comparison copies only. Box color, names, potion kinds and effects, delivery form, counts, positive damage and nonempty custom data SHALL still distinguish stock. Incoming payment and mixed-content boxes retain their existing matching rules.

## REQ-437 Buy order search and stock limits

When a player runs /finditem buy [query], Market shall list only searchable BUY offers for that query or all buy orders when omitted. Direction navigation shall skip empty choices without closing the menu. Existing searches shall retain their grammar.
When authorized editors set a BUY limit, Market shall persist the maximum matching item count (zero means unlimited). Before transferring items or money, Market shall reject entire purchases exceeding current container capacity under that limit. Withdrawals shall immediately free capacity. Website availability shall respect the same limit. SELL and TRADE contracts remain unchanged.
