# Implementation — EnthusiaMarket

## Hanging purchase signs (REQ-414)

The purchase-sign click and break listeners use Paper's `Tag.ALL_SIGNS` material tag so ceiling and wall hanging signs follow the same registered-sign routing and cleanup behavior as ordinary signs. Unregistered signs remain untouched.

## In-game irregular stall region editor (REQ-410)

`/em region edit <stallId>` opens a temporary, operator-only selection in the configured Market world. Left-click solid floor blocks to add polygon corners; right-click or `/em region undo` removes the latest corner from the active floor. Use `/em region addfloor` after completing an outline to start another level, and `/em region removefloor` to discard the active level. Each outline has its own floor height; `/em region height <topY>` sets the shared inclusive maximum scan height. Each footprint contributes air above its marked floor, so upper levels may extend beyond the lower footprint. Overlapping air is deduplicated. For each footprint column, the editor finds the highest solid block within the range and selects every air block below it. `/em region preview` privately renders disjoint cuboid outlines for 30 seconds. One `/em region confirm` after the latest preview writes the entire union; any edit requires another preview. `/em region cancel` discards the draft. The canonical stall ID is a one-block denied marker; exact air volume is stored as `__air_####` child cuboids. Member and owner updates, stall lookup, volume measurement and schematic restore clipping treat those pieces as one stall. Region volume is captured before tenancy cleanup and restored only within the saved component regions. A newly created WorldGuard region still needs `/em import` to register in Market storage.

## Search stock feedback (REQ-380)

SearchResultsMenu.open applies its existing stock filter before constructing a
GUI or looking up stall names. An empty visible set sends query-specific,
localized not-in-stock feedback; an empty raw set retains no-results feedback.
The early return preserves any existing inventory. Both /finditem and /shop
search already use this shared presentation adapter. BUY/admin availability,
explicit out-of-stock display, sorting and pagination remain unchanged.

**Date:** 2026-05-24
**Status:** Bootstrap (emitted by `/spear:init`; extend as components land)
**Owner:** BadgersMC

## 1. Repo layout (canonical)

```
EnthusiaMarket/
├── src/main/kotlin/net/badgersmc/em/
│   ├── domain/             # rules of the game — zero framework imports
│   │   ├── stall/          # Stall, StallId, OwnerRef, RentTerms, StallState, StallRepository
│   │   ├── auction/        # Auction, Bid, AuctionState, AuctionRepository
│   │   ├── shop/           # ShopSign, SignDirection, SignRepository
│   │   └── ports/          # RegionProvider, EconomyProvider, GuildProvider
│   ├── application/        # use cases — imports domain only
│   │   └── ImportStallsService, (planned) RentCollectionService, AuctionLifecycleService, ShopTradeService
│   ├── infrastructure/     # adapters — imports anything
│   │   ├── persistence/    # Database, Migrations, *RepositorySql
│   │   ├── worldguard/     # @Component WorldGuardRegionProvider
│   │   ├── vault/          # @Service LazyEconomyProvider + VaultEconomyProvider
│   │   ├── lumaguilds/     # @Component LumaGuildsGuildProvider
│   │   ├── commands/       # @Command AdminCommands (Nexus Paper)
│   │   ├── (planned) listeners/, scheduler/, bedrock/
│   ├── config/              # @ConfigFile EnthusiaMarketConfig (Nexus DI)
│   └── EnthusiaMarket.kt   # JavaPlugin entry point; creates NexusContext, registers DI + commands
├── src/main/resources/
│   ├── plugin.yml
│   ├── config.yml
│   └── migrations/         # V001__*.sql ...
├── src/test/kotlin/net/badgersmc/em/
│   └── architecture/       # Konsist layer rule test
├── docs/
│   ├── tech-stack.md
│   ├── requirements.md
│   ├── implementation.md
│   └── tasks.md
└── build.gradle.kts
```

## 2. Layer Dependency Rules

The three-layer discipline SPEAR enforces. `/spear:arch` reads this exact section and blocks on violations.

| Layer | Concrete files | May depend on |
|---|---|---|
| `domain/` (rules-of-the-game) | `src/main/kotlin/net/badgersmc/em/domain/**` | nothing outside `domain/` + Kotlin stdlib |
| `application/` (use cases / workflow) | `src/main/kotlin/net/badgersmc/em/application/**` | `domain/` only |
| `infrastructure/` (adapters, frameworks, I/O) | `src/main/kotlin/net/badgersmc/em/infrastructure/**` + `di/**` + `EnthusiaMarket.kt` | anything |

Violations are reported as `file:line:symbol`. Suggested fixes: move the offending type, introduce a port interface in `domain/`, or relocate framework wiring to `infrastructure/`.

## Forbidden Domain Annotations

Framework annotations that must NOT appear on any type under `domain/**`. `/spear:arch` scans for these; the default denylist covers common JVM offenders. Extend the YAML list below for project-specific additions.

```yaml
# Default denylist (always active on JVM projects):
#   org.springframework.*
#   jakarta.persistence.*
#   javax.persistence.*
#   com.fasterxml.jackson.*
#   io.micronaut.*
#   lombok.*
#
# Project-specific patterns: domain must not import Bukkit, Paper, WG, Vault, or Koin.
forbidden:
  - org.bukkit
  - io.papermc
  - com.sk89q.worldguard
  - net.milkbowl.vault
  - org.koin
  - co.aikar.commands
  - co.aikar.idb
  - com.zaxxer.hikari
  - org.geysermc
  - net.badgersmc.nexus
```

## 3. Component design

### 3.1 Stall aggregate (domain)

Root entity for a market stall. Holds owner ref (player UUID or guild id), rent terms, state (vacant/rented/owned/default), and region binding.

- Layer: domain
- Ports / interfaces: `StallRepository`
- Adapters: `infrastructure/persistence/StallRepositorySql`
- Evidence sources consulted: `src/main/kotlin/net/badgersmc/em/domain/stall/Stall.kt`

### 3.2 Auction aggregate (domain)

Timed sale of an escrowed item with anti-snipe extension on late winning bids.

- Layer: domain
- Ports / interfaces: `AuctionRepository`
- Adapters: (planned) `infrastructure/persistence/AuctionRepositorySql`
- Evidence sources consulted: `src/main/kotlin/net/badgersmc/em/domain/auction/Auction.kt`

### 3.3 ShopSign (domain)

Sign registered to a stall region, buy or sell direction, item + price.

- Layer: domain
- Ports / interfaces: `SignRepository`
- Adapters: (planned) `infrastructure/persistence/SignRepositorySql`, listener in `infrastructure/listeners/SignPlaceListener`
- Evidence sources consulted: `src/main/kotlin/net/badgersmc/em/domain/shop/ShopSign.kt`

### 3.4 Ports (domain)

`RegionProvider` (WorldGuard adapter), `EconomyProvider` (Vault adapter), `GuildProvider` (LumaGuilds adapter).

- Layer: domain (port interfaces only)
- Adapters: `infrastructure/worldguard/`, `infrastructure/vault/`, `infrastructure/lumaguilds/`

### 3.5 ImportStallsService (application)

Idempotent: enumerate WG regions matching prefix, upsert Stall rows.

- Layer: application
- Inputs: `RegionProvider`, `StallRepository`, default `RentTerms`
- Evidence sources consulted: `src/main/kotlin/net/badgersmc/em/application/ImportStallsService.kt`

### 3.6 (planned) RentCollectionService (application)

Runs on a scheduler. For each rented/owned stall, debit owner via `EconomyProvider`; on failure mark default; on grace expiry call `Stall.evict()`.

### 3.7 (planned) AuctionLifecycleService (application)

Open, bid, close. Anti-snipe extension implemented in `Auction.placeBid()`; settlement on tick.

### 3.8 (planned) ShopTradeService (application)

Validate sign + actor, perform atomic item ↔ economy swap with rollback on failure.

### 3.9 EnthusiaMarket (infrastructure / JavaPlugin)

Bootstraps NexusContext with classpath scanning, opens Hikari datasource, runs migrations, registers Paper commands via Nexus's Brigadier system.

After registering the DataSource (and before commands/listeners construct any consumer) it builds the shop repository chain: `ShopRepositorySql` → `InMemoryShopLocationIndex` → `IndexedShopRepository`, rebuilds the index from `shopSqlRepo.all()`, and registers the decorator as the sole `ShopRepository` bean (REQ-281/282, PERF-4). `ShopRepositorySql` is deliberately NOT `@Repository` — nexus indexes a bean under its type + interfaces and `getBean(type)` throws on more than one match, so a scanned SQL repo plus the registered decorator would be ambiguous under `ShopRepository`.

### 3.10 ShopLocationIndex (domain port) + IndexedShopRepository (application)

Authoritative in-memory index of which container coordinates host shops, so the hopper-control hot path resolves shop status without a per-event DB query (REQ-281/282).

- Layer: domain (port `ShopLocationIndex`) + application (`InMemoryShopLocationIndex` adapter, `IndexedShopRepository` decorator)
- Ports / interfaces: `domain/shop/ShopLocationIndex` (`shopsAt` / `put` / `remove` / `rebuild`)
- Adapters: `application/InMemoryShopLocationIndex` (coord-keyed map, stdlib only); `application/IndexedShopRepository` decorates any `ShopRepository`, delegates every mutation and reconciles the index, and serves `findByContainer` from the index. Single choke point: all ~25 `ShopRepository` consumers inject the interface, so the decorator covers every mutation path transparently. Sync chosen over `ShopCreated/DeletedEvent` because those events fire on only some create/delete paths.
- Evidence sources consulted: `src/main/kotlin/net/badgersmc/em/domain/shop/ShopLocationIndex.kt`, `src/main/kotlin/net/badgersmc/em/application/IndexedShopRepository.kt`

### 3.11 Ownership integrity transition boundary (26.2 hardening)

Normal ownership changes are coordinated in the application layer instead of allowing each caller to independently remember shops, delegated members, rent state, IP reservations, and WorldGuard synchronization.

- Scope: buyout, direct sell-offer purchase, normal auction settlement, emergency-auction settlement/recovery, administrative eviction, and explicit release to `UNOWNED`.
- Domain invariant: an award to a different owner begins with an empty delegated-member set; a release to `UNOWNED` clears ownership/timing/bid/member state as one operation.
- Shop invariant: previous-owner non-admin shops do not transfer to the successor owner; administrative shops are preserved unless an explicit administrative workflow owns their cleanup.
- Region invariant: ownership awards use `RegionMemberSync`; its WorldGuard adapter already replaces owners and members rather than appending them.
- Emergency-auction invariant: the defaulter may remain recorded only as settlement provenance while `EMERGENCY_AUCTIONING`, but the stall no longer counts as actively held and the defaulter retains no delegated shop/region access.
- Recovery invariant: no-bid and orphan emergency paths use the same canonical release semantics as eviction rather than partial `copy(state = UNOWNED)` mutations.
- Reconciliation invariant: migration/repair logic is conservative, idempotent, and never infers guild/shop ownership from incompatible identifier types.

The Staff moderation provider added in PR #194 is a protected boundary, not another caller of the generic transition cleanup. Its PREPARED / MODERATION_HOLD / RESTORED / RELEASED / QUARANTINED lifecycle, snapshot checksums, moderation revisions, durable locks, player fences, exact shop-freeze restoration, and `MarketRegionAccessCoordinator` behavior remain authoritative under REQ-306 through REQ-313 and REQ-320.

The implementation sequence therefore begins with characterization tests around PR #194 before changing ownership code. Ordinary ownership services must continue to pass through `MarketMutationGate` / acquisition fencing before money or state changes, and repository writes must retain the optimistic moderation revision checks introduced by V028.

### 3.12 BulkRentExtensionService

Administrative deadline credit is an application service, not a synthetic rent payment. `/em rent extendall <duration>` accepts strict positive whole-number `m`, `h`, or `d` durations, selects unlocked `OWNED` and `GRACE` stalls, shifts `nextRentAt`, charges nobody, and isolates per-stall failures. When a deadline is absent, the legacy due-date estimate `ownerSince + collection interval` is used when available, with the command-time `Instant` only as the last-resort baseline. A GRACE stall whose shifted deadline is again in the future returns to `OWNED` through the normal state-change event so frozen shops are released consistently. The command requires `enthusiamarket.admin.rent` and reports updated, recovered, skipped, and failed counts.

The V029 reconciliation is the release-time companion to the runtime invariants above. It repairs only provably stale database state, skips live moderation reservations/holds, preserves guild/admin data, is idempotent, and deliberately leaves WorldGuard to `/em rg resync`. Operator rollout details live in [ownership-integrity-26.2.md](ownership-integrity-26.2.md).

## 4. Data flows

### 4.1 Stall import (REQ-002)

1. Operator runs `/em import`.
2. `AdminCommands.import()` calls `ImportStallsService.run()`.
3. Service queries `RegionProvider.regionsWithPrefix(world, prefix)`.
4. For each region, `StallRepository.upsert(Stall(...))` (idempotent by region id).
5. Service returns count; command replies.

### 4.2 Rent collection (REQ-003 → REQ-004)

1. Scheduler fires interval tick.
2. `RentCollectionService.tick()` iterates `StallRepository.allLeased()`.
3. For each stall: compute due, call `EconomyProvider.withdraw(owner, amount)`.
4. Success → record payment; failure → `Stall.markDefault(now)`.
5. If `now > stall.defaultedAt + gracePeriod` → `Stall.evict()`; persist.

### 4.3 Shop transaction (REQ-005 → REQ-006)

1. Listener catches `PlayerInteractEvent` on registered sign.
2. `ShopTradeService.execute(sign, actor)` validates ownership and inventory space.
3. Inside a try block: economy debit → item transfer → economy credit owner.
4. On exception: reverse any completed step (REQ-040).

### 4.4 Auction lifecycle (REQ-007 → REQ-009)

1. `/em auction start <duration> <price>` → escrow held item into auction lot.
2. `/em bid <id> <amount>` → `Auction.placeBid(...)` returns new state; anti-snipe extends `endsAt`.
3. Scheduler tick finds expired auctions → settle: item to bidder, fee to system, remainder to seller.

### 4.5 Bedrock form (REQ-011)

1. Player opens stall menu via command or sign click.
2. Bedrock dispatcher checks `FloodgateApi.isFloodgatePlayer(uuid)`.
3. If true → render Cumulus form; else → Bukkit inventory GUI.

Floodgate is optional on servers without Bedrock clients. If its API cannot link at menu detection time, `PlatformDetectionService` treats the player as Java and retains the ordinary inventory-menu path (REQ-412).

### 4.6 Hopper control hot path (REQ-281/282)

1. `InventoryMoveItemEvent` fires (once per hopper transfer tick, the highest-frequency event on the server).
2. `HopperControlListener` resolves source + destination container blocks and calls `shopRepository.findByContainer(...)`.
3. The injected `IndexedShopRepository` answers from `InMemoryShopLocationIndex.shopsAt(...)` — an O(1) coordinate lookup, no DB query on the server thread.
4. If a shop is found, the listener cancels the move when `hopperAllowOut` (source) / `hopperAllowIn` (destination) is false; otherwise the event passes through.
5. The index stays correct because every shop mutation flows through `IndexedShopRepository` (4.3 and the management/guild services), and `onEnable` rebuilds it from persistence.

### Search direction and material-family matching (REQ-343/344)

`ShopSearchService.SearchMode` selects the owner's `SignDirection`; `SearchResultsMenu` combines that selection with the existing stock filter before sorting and pagination. Its copy path retains mode on sort, stock and page changes; the direction control resets page one. Both `/finditem` and `/shop search` reuse that menu and preserve their query syntax, completion and permission checks.

Generic shulker matching stays in `ShopSearchService` alongside existing categories. `shulker` and `shulker_box` include all modern shulker colors; exact-color queries, nested shulker/bundle search, opt-in gating and traversal bounds retain their existing semantics. Query casing uses Locale.ROOT. No persistence, payment, companion or trade-service contract changes.

## 5. Briefing contract for subagent dispatch

Every worker dispatch (`Agent` tool call) for implementation work carries:

- Exact file paths to create / modify.
- Pre-verified signatures (from context7, library source on disk, or `mgrep`).
- The failing test (path + test name) for TDD tasks.
- Acceptance criteria — which test goes green; which files MUST NOT change.
- Forbidden actions — scope fences.
- The task's `Evidence:` block verbatim.

Tasks whose full briefing exceeds ~1500 tokens are decomposed further by `/spear:spec` before dispatch.

## 6. Versioning

Semantic versioning. Start at `0.1.0`. Bump major on breaking public-API or DB schema change (migrations always additive within a major).

## 7. REQ-332 item-frame policy

`EntityLimitGroup.appliesTotalTo` owns the domain decision that a normal/glow frame with an effective negative per-type cap is unlimited. `EntityLimitListener` applies that decision before its existing shared-total check, preserving per-type checks, per-stall allowance merging, event wiring and counts for other entities. The bundled `entitylimits.yml` uses `-1` for both frame types in every kind. No runtime API, permission or persistence schema changes are required.

## 8. REQ-334 private chat input adapter

ChatPriceListener claims pending create-price and bulk-quantity input at LOWEST on the legacy AsyncPlayerChatEvent before RoseChat's LOW-priority broadcaster. AsyncChatEvent remains the fallback; both handlers ignore cancelled events so propagated legacy cancellation cannot schedule duplicate processing. Cancellation occurs before scheduling the existing menu handler onto the server thread. No pending prompt means no cancellation or callback. Input parsing, permissions and persistence are unchanged.

## 9. Out of scope (this doc)

- Per-component code-level docs — owned by each component's own KDoc.
- CI configuration — owned by `tech-stack.md` §CI and the workflow file itself.

## Expanded category lookup (REQ-377-379)

SearchCategory owns the shared stdlib vocabulary/aliases used by query parsing and completion. MarketSearchQuery distinguishes AUTO, exact ITEM and strict CATEGORY modes. SearchCategoryMaterials supplies bounded material-family predicates; shop metadata/display names never determine membership. ShopSearchService parses once per candidate shop before its existing depth/item-budget traversal. Bare prefixes and legacy wood substring coverage are retained; stone/flower aliases remain strict. Exact selectors resolve colliding category/material names. Category queries suppress misleading single-material price tickers.

Both command adapters use the shared parser/matcher/completion/ticker behavior. The /finditem adapter retains asynchronous repository reads/server-thread metadata handling and now forwards the existing private trail callback like /shop search. Permission, state/persistence and trade behavior are unchanged. Runtime-derived catalog data exports through a test for an interactive review simulation; it is not a live market connection.

## Private finder outline (REQ-381/382)

RegionProvider exposes an optional platform-free Footprint; WorldGuard supplies cuboid outer edges or polygon block-center vertices and returns null for unsupported geometry. FinderTrailService captures it once on selection. FinderOutlinePlanner samples bottom/top footprint edges around shop height, prioritizes corners/marker and widens spacing under caps. FinderTrailTracker owns both direction and bounded arrival phases, replacement and one shared rotating particle budget. The Bukkit adapter normalizes color/size and sends END_ROD direction/DUST outline particles only through the target Player, skipping unloaded chunks. The existing general ParticleBorderService is unchanged. No SQL, terrain load, entity persistence, block mutation, permission or trade changes are introduced.

## Guild-shop XP (REQ-342)

See [guild-shop-xp.md](guild-shop-xp.md) for policy, payment boundary, journal states and SPEAR evidence.

## Guild stall accounting (REQ-384, REQ-385 and REQ-383)

Plain domain values allocate FIFO units and exact integer payment shares. Paper
adapters capture immutable guild/stall/item/actor observations; the single-worker
forced-file outbox orders their transactional SQL delivery. Additive migration
V033 stores receipt IDs, remaining lots, stock events and sale attribution.
Reporting adapters authorize through the existing GuildProvider and reuse date
window values. No economic write path or XP policy is added by reporting.
See [stall-accounting.md](stall-accounting.md) for proof and release boundaries.

## Routed finder and glowing displays (REQ-388/389)

REQ-386 privacy refinement: FinderWaypointPrivacy filters outgoing waypoint packets at the optional PacketEvents infrastructure boundary. A concurrent per-viewer UUID allowlist admits only the explicitly selected destination; UNTRACK remains unconditional and unrelated packets are untouched. Player/named/other waypoints are blocked while idle and active. Initialization removes already cached online-player markers; shutdown clears guide output before unregistering the filter. No Bukkit queries run on the packet thread, and no gamerules, attributes, schema or companion APIs change. See finder-privacy-verification.md for regression and delivery evidence.

REQ-387 command dispatch uses explicit `trail stop` and `trail mode` Nexus subcommands. The pinned Paper registrar attaches execution only after the final declared argument and does not honor Kotlin parameter defaults; stop therefore declares no arguments, while mode declares one required value. The existing finder service owns all cleanup and preference validation. A regression test scans the actual command class and executes the actual Nexus-built Brigadier tree, including permission denial and console behavior.

FinderRoutePlanner owns bounded explicit-graph shortest paths; FinderPulsePlanner samples the remaining polyline with a time phase. FinderTrailTracker advances route points and preserves the selected shop as its arrival target. FinderBeamPlanner emits complete footprint edges/pillars plus an exact-sign box. FinderGlowRenderer owns private, nonpersistent Paper display lifecycle and global/per-recipient caps; owned UUIDs are excluded from EntityLimitListener rescans. Existing particles remain the fallback. FinderClientSupport centralizes optional Floodgate detection with a null-safe absent-runtime path. No domain imports Bukkit, no schema or companion API changes. Configuration and operator route examples: finder-enhancements.md. SPEAR evidence: finder-enhancements-verification.md.

## Ownership access recovery

StallRegionAccessService shares lifecycle-aware region access replacement between the startup/world-load listener and administrative resync. The database remains authoritative; automatic recovery touches no rent, shops, flags or member records. Moderation holds/reservations and seller-owned auctions are preserved. See [stall-access-recovery.md](stall-access-recovery.md) for ticket evidence, the state matrix, dated-snapshot limits and verification.

Management rejects forfeited, vacant and held ownership provenance. StallMemberService consults the durable moderation gate and saves additions before external grants; repeating a persisted addition retries its projection. Existing seller-auction access and current legitimate members are retained.

## Native management UI corrections

ShopCommands registers an explicit zero-argument delete handler alongside the existing mode handler. SearchResultsMenu distinguishes a new command search from an in-menu filter transition so empty filters close previous results without closing unrelated inventories on initial empty searches. BulkTrustMenu supplies localized selection text through the compatible `sel` placeholder; confirmation remains the persistence boundary. Requirements390–392 and evidence: [native-ui-fixes-verification.md](native-ui-fixes-verification.md).

REQ-393 similarly registers an explicit player-name-only trust handler that delegates to the existing `menu` path. The mode overload preserves explicit menu/all behavior; no GUI, application service or permission policy changes. Evidence: [trust-command-verification.md](trust-command-verification.md).

REQ-395 keeps owner-list availability presentation separate from trade eligibility: BUY entries explain live capacity/funds checks, admin entries use localized Unlimited stock, and finite SELL/TRADE counts retain stock division. Localized status components are serialized as MiniMessage before entering Nexus's parsed string placeholder, preserving existing styles and templates without component debug output. See [owner-display-verification.md](owner-display-verification.md).

Weekly solo award attribution reads the stall owner's current Paper name on the trade thread. At startup an infrastructure adapter reads the server profile cache once for last-known names, keyed by exact UUID. Ambiguous names are ignored. The captured UUID remains the stall owner and NPC representative even when the shop was created by a different player.

## Safe stall region removal and overlap trimming (REQ-415)

`/em region delete <stallId>` removes the exact canonical WorldGuard root and `__air_` children and unregisters the Market stall only when its state is `UNOWNED`. The repository refuses deletion when SQL foreign keys or retained access/auction-award references exist. WorldGuard state is restored if Market unregistering fails. On region preview, candidate air blocks already contained by another canonical stall are removed from the draft before cuboid generation. The preview reports the number trimmed; the other stall remains untouched. An empty remainder is rejected. Confirmation revalidates and saves only if the resulting boxes and trim count still match the fresh preview.

`/em region audit` is a read-only operator check for overlaps already present in WorldGuard. It compares logical stalls using their actual regions, treats air pieces as the geometry when present, allows vertically stacked regions with disjoint Y ranges, and reports pairs that exceed its bounded legacy-shape scan budget as unverified. It never edits or deletes regions.

## Complete purchase-price import (REQ-420)

`/em sign prices import <file>` accepts a UTF-8 `stall_id,price` CSV from the plugin's `purchase-sign-prices` data folder. The application validates exact equality with all registered stall IDs before persistence. The SQL repository confirms every target has a bound purchase sign and updates all matching signs in a single transaction; failed validation or SQL work rolls back. The command then redraws updated signs whose chunks are loaded and refreshes the cache for later redraws. Auction lots are unaffected. The current size-based BUILD schedule is preserved at `docs/data/build-stall-prices.csv`.

## Auction recovery and batch price floors

The normal auction lookup is time bounded. Emergency orphan recovery instead checks the persisted OPEN state so that an expired bid remains pending settlement. Cancellation and settlement use the auction transition transaction to save any stall release and refund obligation together. Cache invalidation, shop cleanup and region updates run after the database commit.

A sized batch reads purchase sign prices once, uses the highest price per stall as a minimum, and applies any higher command floor. Each lot uses the guarded SQL listing transaction already used by the reviewed CSV flow.

## Stall base rent and readable deadlines (REQ-426, REQ-427)

Auction settlement saves the amount paid and the base rent in the same transaction as ownership. The registered stall price is used when present. For a signless stall, a previously recorded base rate or that auction's opening bid supplies the rate. A direct purchase records its sign price. Private sale and ownership release preserve the stored base rate.

V041 backfills the rate without rewriting winning bids, ownership, payment records or due dates. It checks registered prices first, then closed lots with a matching buyer and winning amount while excluding known refunds, then legacy flat rates. A legacy stall with insufficient evidence has no base charge. A moderation hold or restore leaves the independent base-rate column intact.

The sign and renewal services read the same rate. Chat formatting is applied at the presentation boundary using explicit UTC for absolute timestamps and words for command duration confirmations.


## Shop creation in subdivided stalls (REQ-431)

The sign-text handler and shop setup menu share a WorldGuard lookup. It maps applicable `__air_` regions to the logical stall ID before consulting the stall repository, using the same naming convention as stall access checks. The lookup preserves applicable-region order and direct IDs for standalone regions. Both creation paths use it to check that the sign and attached container belong to the same stall. The menu revalidates this at confirmation. The change uses the existing menu and sign layouts, permission checks, and stored data.


## Guild bidding by personal stall owners (REQ-433)

The auction service checks the acting player's personal tenancies for guild-funded bids. The same check runs before a guild award. Escrow already accepted from an ineligible nominee follows the existing durable refund path. Another authorized member can become the nominee by placing a valid higher bid for the same guild. Active, overdue and seller-owned auction tenancies all count.

## Stall ownership conversion (REQ-430)

The command prepares a 30-second confirmation and checks the same tenancy, guild and destination again on confirmation. The SQL transaction changes ownership, prunes obsolete stall access and transfers non-admin shop authority. It retains shop IDs, locations, stock, values and historical records, and leaves the paid-through date and original acquisition untouched. Projection repair uses current persisted ownership if a guarded write loses the race. Existing refund calculation determines whether a future period could be refunded to the wrong owner.


## Editable stall floors (REQ-432)

The separate floor editor uses the existing WorldGuard interior as its boundary. It selects a solid exposed surface directly below that interior at each marked elevation. Previously approved floor holes remain eligible for replacement. Gold particles show the editable layer. Confirmation replaces only the floor components, which participate in ownership and guild access synchronization and stall overlap checks. Existing root and air regions keep their geometry, flags and rosters.

## Guild-name bidding suggestions (REQ-429)

The guild argument of /em bidguild uses Brigadier's quotable string grammar. The suggestion provider reads eligible guild names from the auction service, filters prefixes case-insensitively, and escapes names for that argument. The existing resolution and guild-bank authorization handle the submitted name or UUID, and the optional argument still defaults to the player's sole eligible guild.

## REQ-436 - Owner mob buckets

The settings repository stores an owner-scoped boolean with a default of true for existing and new tenancies. The existing settings editor checks the current ownership, guild permission and revision. The bucket guard validates the destination before emptying, then pairs the authorized interaction with the matching Paper spawn. Transient WorldGuard regions follow editable stall geometry and are removed on shutdown. Unpaired spawns are evaluated against the original region policy, and entity caps are checked before bucket consumption.

WorldGuard resolves an inherited Market spawn denial at the editable region's priority. The transient allowance takes precedence over that inherited denial. Bucket validation evaluates other overlapping spawn denials at the original priorities, and keeps the editable boundary and authorization checks.

Paper can put water in the adjacent block and still spawn the mob at the clicked liquid container. The stall guard checks the fluid destination and possible mob spawn positions against the same editable stall before emptying. A full-height collision can lift the mob into the block above, so that position must also pass the same checks when relevant.
