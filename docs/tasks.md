
# Tasks — EnthusiaMarket

## Hanging purchase signs (REQ-414)

- [x] Spec/prove: Paper 26.2 documents `Tag.ALL_SIGNS` as the all-sign material tag; prior click/break filters used `Tag.SIGNS` plus `Tag.WALL_SIGNS` and did not explicitly cover hanging variants.
- [x] Engine/refine: click and break listeners now use `Tag.ALL_SIGNS`. Regression drives right-click events for both `OAK_HANGING_SIGN` and `OAK_WALL_HANGING_SIGN` through the real listener and verifies they are routed and cancelled.
- [x] Run full suite, detekt and shaded build. Evidence: `purchase-sign-hanging-verification.md`.
- [x] Review/merge fork PR after multi-floor requirement IDs were reconciled. Build deployment and native client verification remain separate.

- [~] **FLOODGATE-412** — Source fallback and regression are complete; the clean 1,275-test suite passes with 17 environment skips, the shaded JAR builds and Java 21 Detekt passes. Hosted PR review, merge and Build activation remain separate gates. See `floodgate-optional-detection-verification.md`.

- Market text uses the Balanced palette for chat, menus, signs and weekly showcases. Shop creation spells out the selected direction. Verify stock locale upgrades, preserved overrides and repeat startup with BalancedLocaleUpgradeTest. Native Java and Bedrock visual acceptance remains pending.

- [~] WEEKLY-STALL-DISPLAYS — Add independent closed-week player and guild holograms and representative NPCs. Automatic awards use archived sale-time identities and a verified closed-week coverage interval. See weekly-stall-displays.md for configuration and native acceptance.

- [~] WEBSITE-SALES-ATTRIBUTION — REQ-402/403/404/405: preserve sale-time stall and guild IDs through history and legacy-compatible outbox; prepare a bounded authenticated public exporter without guessing historical ownership. Solo-only feed is incomplete; assess binary compatibility, guild eligibility and restore handling before delivery. Evidence: website-sale-attribution-plan.md. TEST recorded one redstone purchase at 11 raw gold and verified one tracker trade across consecutive scheduled polls. The full server rollback rehearsal and a complete qualifying week are still open.
- [~] SHOP-398 — Add safe sale-time counterparty context to guild shop system payments and reversals; preserve XP, permission, old-record, rollback, and runtime compatibility. Source and draft tests in progress; local and hosted tests, review, mobile preview QA, and native acceptance pending. See shop-counterparty-evidence.md.

- [~] STOCK-386 — Correct stale purchase and bulk availability after sales; retain authoritative transaction checks. TEST previously reproduced a green confirmation after the final item sold, with the repeated payment safely rejected. Focused interaction tests and full local test suite passed (1,021 tests, 14 skipped); native client acceptance and review remain pending. Project-local EARS and state helpers are absent.

- [x] INTEGRATE-380 — Reconcile #215/#213/#214, distinguish direction no-match from stock shortage, preserve inventory and approved controls, prove nine stock regressions and the clean 899/915-case bundles, refine actionable exact-head static findings and refresh the private mobile preview. Evidence: search-stock-integration.md. Hosted workflow approval, maintainer merge, network pins and Minecraft acceptance remain separate gates.

- [~] **TDD-340** Guild stall read API (REQ-340/341): API, current-member authority shared with PR #197, ownership filtering, offline roster freshness, denied/failed reads, held stalls and asynchronous boundaries implemented. Evidence: docs/guild-stall-api.md, GuildStallQueryTest and GuildStallReadProviderTest; clean full and focused local checks passed. Deliver as dependent canonical PR; hosted final-head/live acceptance remain separate. No merge or production change. Project-local EARS/state helpers are absent.

## Storage maintenance (2026-10-07)

- [x] NOTIFY-345 — REQ-345/346/347: reproduce unavailable join storage; isolate SQL on bounded worker, deliver on server thread, acknowledge snapshot watermark, retain unread rows across failure/rejection/disconnect/disable.
- [x] NOTIFY-REVIEW — PR #201 published; exact-head Codacy passed, no human review findings returned. Hosted workflows require maintainer approval; production/client acceptance remains separate.
- [x] HISTORY-DURABILITY: REQ-348/349/350; forced local records, bounded delivery and transactional receipts. Combined #197/#198/#200/#201 source passed 869 cases, zero failures/errors, twelve external skips; all eleven DB cases executed separately on isolated MariaDB. Paired companion runtime contract passed. See history-durability-verification.md.
- [x] HISTORY-REVIEW: #202 published; prior Codacy finding resolved. Prepared guild stack incorporated and migration fixture conflict resolved; merge rehearsal with #199/#203/#204 passed 885 cases and Detekt. Fresh combined-head hosted checks pending. Dependencies #197/#198/#200/#201 plus Guilds #212 release and production/client acceptance remain separate.

**Date:** 2026-05-24
**Status:** Bootstrap (emitted by `/spear:init`; extend via `/spear:spec`)

Tags: `TDD` (failing test before code), `DOC` (markdown / template authoring), `INFRA` (manifests, CI, repo plumbing).
State legend: `[ ]` not started, `[~]` in progress, `[x]` done, `[!]` blocked.

## Search stock feedback (REQ-380)

- [x] STOCK-380: reproduce empty-menu inventory replacement, guard the shared
  search presentation before GUI/stall lookup creation, and preserve complete
  trades, mixed stock, BUY/admin semantics and explicit out-of-stock display.
  Evidence: SearchResultsStockFeedbackTest (7 cases; 4 red before guard, all
  green after); canonical clean 781-case suite, architecture and Detekt pass.
  See finditem-stock-verification.md for artifact, preview and delivery limits.

## Item data component preservation (REQ-300, REQ-301)

Reported: Ominous keys purchased from market have their data components stripped, making them non-functional. Root cause: (1) `ItemStackSerializer.deserialize()` round-trips through legacy `ItemStack.serialize()`/`deserialize()` Map format which drops modern Paper 1.21+ data components. (2) SELL/TRADE trade paths deliver `sellStack.clone()` (deserialized template) instead of items cloned from the actual container inventory.

- [x] **TDD-300** — ItemStackSerializer preserves data components through round-trip
  References: REQ-300
  Tag: TDD
  Description: Remove the `ItemStack.deserialize(item.serialize())` round-trip from `ItemStackSerializer.deserialize()`. The `deserializeBytes()` path already handles data version migration internally in Paper 1.21+. Add a test that creates an ItemStack with a custom data component, serializes it, deserializes it, and verifies the component is preserved. Also verify that material, amount, display name, enchantments, and lore survive the round-trip.
  Evidence: `src/main/kotlin/net/badgersmc/em/application/ItemStackSerializer.kt:35`, `src/test/kotlin/net/badgersmc/em/application/ItemStackSerializerTest.kt`

- [x] **TDD-301** — Trade execution delivers container items not templates
  References: REQ-301
  Tag: TDD
  Description: Change `executeSellTransaction`, `executeBarterTransaction`, and `executeSlotTradeTransfer` to collect the items removed by `removeSimilar` and add THOSE to the player inventory, instead of `sellStack.clone()`. Add a test that verifies a SELL trade delivers items with the same NBT/display name as the items in the container (not the deserialized template).
  Evidence: `src/main/kotlin/net/badgersmc/em/application/ContainerTradeService.kt:206-229,393-408,538-545`, `src/test/kotlin/net/badgersmc/em/application/ContainerTradeServiceTest.kt`

## Sign item display names & truncation (REQ-299)

Reported: Netherite_Ingot (15 chars) doesn't show on sign. Custom anvil names lost.

- [ ] **TDD-299** — Sign renderer uses custom display name with truncation
  References: REQ-299
  Tag: TDD
  Description: Modify `ShopSignRenderer.lines()` to accept `displayName: Component?` — when non-null, use the custom display name with color preserved; otherwise fall back to `sellMaterialName`. Truncate plain text to 14 chars + "…" when longer, preserving the original Component's style. Update `SignPlaceListener` (pass `held.itemMeta?.displayName()`) and `CreateShopMenu.writeSignText()` (pass deserialized ItemStack's display name) to supply the custom name. Failing test first: custom name shown on sign line 1; long name truncated with "…" retaining color; no custom name falls back to Material.name.
  Evidence: `src/main/kotlin/net/badgersmc/em/application/ShopSignRenderer.kt`, `src/main/kotlin/net/badgersmc/em/infrastructure/listeners/SignPlaceListener.kt:130-200`, `src/main/kotlin/net/badgersmc/em/interaction/gui/CreateShopMenu.kt:248-264`, `src/main/kotlin/net/badgersmc/em/application/ItemStackSerializer.kt`, `net.kyori.adventure.text.Component`, `net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer`, `net.kyori.adventure.text.format.NamedTextColor`

---

## Milestone M0 — Architectural baseline

### INFRA tasks

- [x] **INFRA-01** — Add GitHub Actions build workflow
  References: REQ-101, tech-stack.md §7
  Tag: INFRA
  Description: Create `.github/workflows/build.yml` running `./gradlew test shadowJar` on push and PR for JDK 21.
  Evidence: ``

- [x] **INFRA-02** — Wire Konsist dependency for architecture tests
  References: REQ-101, implementation.md §2
  Tag: INFRA
  Description: Add `com.lemonappdev:konsist:0.17.3` testImplementation to `build.gradle.kts`. Confirm `src/test/kotlin/architecture/LayerRulesTest.kt` compiles and passes.
  Evidence:
  ```
  context7:/lemonappdev/konsist-documentation (version + setup)
  jar:com.lemonappdev:konsist:0.17.3 → com/lemonappdev/konsist/api/{Konsist,architecture/{Layer,KoArchitectureCreator}}.class (verified package + signatures)
  build.gradle.kts:46 (testImplementation added)
  src/test/kotlin/architecture/LayerRulesTest.kt (corrected import: com.lemonappdev.konsist.api.architecture.KoArchitectureCreator.assertArchitecture)
  ./gradlew test --tests "net.badgersmc.em.architecture.LayerRulesTest" → BUILD SUCCESSFUL
  ```

- [x] **INFRA-03** — Extend `config.yml` to full spec
  References: REQ-003, REQ-004, REQ-007, REQ-008, REQ-009, REQ-010, REQ-011, docs/config.md
  Tag: INFRA
  Description: Replace `src/main/resources/config.yml` with the full key set in `docs/config.md` (rent, auction, shop, lumaguilds, bedrock, debug sections) including documented defaults. Confirm `Database.open` and `EnthusiaMarket.onEnable` continue to read existing keys without regression.
  Evidence: ``

- [x] **INFRA-04** — Add permissions block to `plugin.yml`
  References: REQ-022, docs/permissions.md
  Tag: INFRA
  Description: Copy the `permissions:` block from `docs/permissions.md` into `src/main/resources/plugin.yml`. No code wiring yet — perms are checked per-command as they land.
  Evidence: ``

### DOC tasks

- [x] **DOC-01** — Snapshot pinned external schemas
  References: tech-stack.md §4
  Tag: DOC
  Description: Create `docs/refs/` and snapshot WorldGuard 7.0.9, Vault 1.7, Cumulus 2.0, and LumaGuilds public API surface so breaking upstream changes surface in review.
  Evidence: ``

---

## Milestone M1 — Shop signs (REQ-005, REQ-006, REQ-020)

### TDD tasks

- [x] **TDD-10** — Persist ShopSign via SignRepositorySql
  References: REQ-005, REQ-020, implementation.md §3.3
  Tag: TDD
  Description: Write a failing test in `src/test/kotlin/net/badgersmc/em/infrastructure/persistence/SignRepositorySqlTest.kt` asserting upsert + findById round-trip against an in-memory SQLite Hikari pool. Run, confirm red.
  Evidence: ``

- [x] **TDD-11** — Implement SignRepositorySql + migration V002
  References: REQ-005, REQ-020, REQ-042
  Tag: TDD
  Description: Add migration `V002__shop_signs.sql` and `SignRepositorySql` to flip TDD-10 green. No behaviour not asserted by the test.
  Evidence: ``

- [x] **TDD-12** — Sign placement listener registers sign
  References: REQ-005, implementation.md §3.3
  Tag: TDD
  Description: Failing MockBukkit test placing a shop-format sign inside a stall region triggers `SignRepository.upsert`. Confirm red.
  Evidence: ``

- [x] **TDD-13** — Implement SignPlaceListener
  References: REQ-005
  Tag: TDD
  Description: Add `infrastructure/listeners/SignPlaceListener` and register in `EnthusiaMarket.onEnable`. Green.
  Evidence: ``

- [x] **TDD-14** — Atomic shop trade rollback on item failure
  References: REQ-006, REQ-040, REQ-043
  Tag: TDD
  Description: Failing test: buyer with insufficient inventory triggers debit then rollback, leaving balance unchanged. Confirm red.
  Evidence: ``

- [x] **TDD-15** — Implement ShopTradeService with rollback
  References: REQ-006, REQ-040
  Tag: TDD
  Description: Add `application/ShopTradeService` invoking `EconomyProvider` then item swap, with reverse-on-failure. Green.
  Evidence: ``

---

## Search filtering follow-up (2026-10-07)

- [x] **SEARCH-343** — REQ-343: direction/stock regressions reproduced before the fix; actual shared-menu clicks prove mode retention through sort/stock/page changes, reset to page one, and the ANY -> SELL -> BUY -> ANY cycle. Existing command syntax/completion/permissions are unchanged.
- [x] **SEARCH-344** — REQ-344: generic colored-shulker and nested-bundle regressions reproduced before the fix; all 17 modern shulker materials, exact-color exclusions, nested contents and disabled search passed. Traversal bounds are unchanged. A host-locale regression also passes.
- [x] **SEARCH-345** — Clean full and final-source tests/build/coverage passed: 783 cases, zero failures/errors, seven existing skips. All 19 service/filter/navigation cases ran without skips; architecture and SQL search tests are included. Java-21 Detekt and diff whitespace checks passed. Local unmerged artifact/version/hash and live/client boundaries are in docs/search-filters-verification.md. Project-local EARS/state helpers remain absent; no validator success is claimed.
- [ ] **SEARCH-RELEASE** — Inspect exact published-head hosted findings; maintainer workflow approval/review/merge, combined canonical network build and real Java/Bedrock acceptance remain distinct delivery gates. No production change.

## Milestone M2 — Rent collection (REQ-003, REQ-004, REQ-041)

### TDD tasks

- [x] **TDD-20** — Compute rent due per stall
  References: REQ-003, implementation.md §4.2
  Tag: TDD
  Description: Failing unit test on `RentTerms.amountFor(stall)` covering formula and flat-rate variants. Confirm red.
  Evidence: ``

- [x] **TDD-21** — Extend RentTerms if needed and pass tests
  References: REQ-003
  Tag: TDD
  Description: Minimal change to `domain/stall/RentTerms.kt` to satisfy TDD-20. Green.
  Evidence: ``

- [x] **TDD-22** — RentCollectionService debits owners
  References: REQ-003, REQ-021
  Tag: TDD
  Description: Failing test: scheduler tick on N rented stalls calls `EconomyProvider.withdraw` N times with correct amounts. Confirm red.
  Evidence: ``

- [x] **TDD-23** — Implement RentCollectionService
  References: REQ-003
  Tag: TDD
  Description: Add `application/RentCollectionService` and Bukkit-scheduler wiring. Green.
  Evidence: ``

- [x] **TDD-24** — Default + eviction on insufficient balance
  References: REQ-004
  Tag: TDD
  Description: Failing test: owner balance < rent → stall marked default; after grace period, `Stall.evict()` called and persisted. Confirm red.
  Evidence: ``

- [x] **TDD-25** — Implement default + grace handling
  References: REQ-004
  Tag: TDD
  Description: Add default/grace logic to `RentCollectionService` and `Stall`. Green.
  Evidence: ``

- [x] **TDD-26** — Disable services when Vault missing
  References: REQ-041
  Tag: TDD
  Description: Failing test: enabling plugin with no Vault provider skips scheduler registration and logs single error. Confirm red.
  Evidence: ``

- [x] **TDD-27** — Implement Vault-absent degradation
  References: REQ-041
  Tag: TDD
  Description: Guard rent/auction/sign wiring in `EnthusiaMarket.onEnable`. Green.
  Evidence: ``

---

## Milestone M3 — Auctions (REQ-007, REQ-008, REQ-009)

### TDD tasks

- [x] **TDD-30** — AuctionRepositorySql round-trip
  References: REQ-007, REQ-020
  Tag: TDD
  Description: Failing test for upsert + findOpen with serialized item. Confirm red.
  Evidence: ``

- [x] **TDD-31** — Implement AuctionRepositorySql + migration V003
  References: REQ-007, REQ-020, REQ-042
  Tag: TDD
  Description: Add migration and repo to flip TDD-30 green.
  Evidence: ``

- [x] **TDD-32** — Auction start escrows item
  References: REQ-007
  Tag: TDD
  Description: Failing MockBukkit test: `/em auction start` removes item from inventory and persists auction. Confirm red.
  Evidence: ``

- [x] **TDD-33** — Implement AuctionLifecycleService.start
  References: REQ-007
  Tag: TDD
  Description: Add service + ACF subcommand. Green.
  Evidence: ``

- [x] **TDD-34** — Anti-snipe extends end time
  References: REQ-008
  Tag: TDD
  Description: Failing test on `Auction.placeBid` within anti-snipe window extends `endsAt`. Confirm red. (Note: domain `Auction` already has anti-snipe rule scaffolded; verify and harden.)
  Evidence: ``

- [x] **TDD-35** — Bid command + persistence
  References: REQ-008
  Tag: TDD
  Description: Failing MockBukkit test: `/em bid` validates funds and writes new bid. Confirm red.
  Evidence: ``

- [x] **TDD-36** — Implement bid command + persistence
  References: REQ-008
  Tag: TDD
  Description: Add `BidCommand` + service call + repository update. Green.
  Evidence: ``

- [x] **TDD-37** — Auction settlement on expiry
  References: REQ-009, REQ-040
  Tag: TDD
  Description: Failing test: expired auction with winning bid transfers item to bidder, pays seller minus fee, atomically. Confirm red.
  Evidence: ``

- [x] **TDD-38** — Implement settlement tick
  References: REQ-009
  Tag: TDD
  Description: Add scheduler tick to settle expired auctions with rollback on failure. Green.
  Evidence: ``

---

## History filter delivery (2026-10-08)

- [x] HISTORY-FILTER-356: User accepted feature request 8 only. Preserve /shop history [page]; add today/all/range paging, ISO inclusive dates, server timezone and owner-or-buyer visibility. All means retained rows.
- [x] HISTORY-FILTER-PROVE: Execute missing-command regression before implementation; verify SQL boundaries before paging, stable ties, privacy, DST, invalid dates and preserved next-page scope.
- [x] HISTORY-FILTER-REFINE: Clean full suite 788 cases, zero failures/errors, eight external skips; new MariaDB case executed natively without skips. Detekt, architecture and wiki/locale checks passed. Published #205; combined maintenance rehearsal passed 899 cases without failures/errors and merges cleanly. Exact-head review/hosted workflow gates are recorded separately in the PR description. Project-local EARS/state helpers are absent; manual evidence is maintained. No stall resets, export/contributor features, retention change or production action.

## Milestone M4 — Guild ownership + Bedrock UI (REQ-010, REQ-011)

### TDD tasks

- [x] **TDD-40** — Guild stall authorization
  References: REQ-010
  Tag: TDD
  Description: Failing test: guild member with required rank passes `Stall.canManage(actor)`; lower rank fails. Confirm red.
  Evidence: ``

- [x] **TDD-41** — Replace LumaGuilds stub with real adapter
  References: REQ-010, implementation.md §3.4
  Tag: TDD
  Description: Implement `LumaGuildsGuildProvider` against actual LumaGuilds API. Green.
  Evidence: ``

- [x] **TDD-42** — Bedrock player gets Cumulus form
  References: REQ-011
  Tag: TDD
  Description: Failing test: stall menu dispatch for Bedrock-tagged UUID invokes Cumulus form sender, not Bukkit GUI. Confirm red.
  Evidence: ``

- [x] **TDD-43** — Implement Bedrock dispatcher
  References: REQ-011
  Tag: TDD
  Description: Add `infrastructure/bedrock/UiDispatcher` checking `FloodgateApi`. Green.
Evidence: ``

---

## Milestone M5 — ItemShops port (container-linked GUI shops)

References: REQ-012 through REQ-023

### INFRA tasks

- [x] **INFRA-10** — Add IFramework + Cumulus compile dependencies
  References: REQ-014, REQ-011
  Tag: INFRA
  Description: Add `com.github.stefvanschie.inventoryframework:IF:0.11.6` and `org.geysermc.cumulus:cumulus` as compileOnly deps. Create `Menu` interface + `MenuFactory` routing Java vs Bedrock.
  Evidence: ``

### TDD tasks

- [x] **TDD-50** — Create shop_items db migration + ShopRepositorySql
  References: REQ-020, docs/tech-stack.md §3
  Tag: TDD
  Description: Failing test for shop_items table round-trip: upsert + findById with sign pos, container pos, owner, sell/cost items (ItemStack serialized), trusted set, hopper flags, frozen flag. Implement V004 migration + ShopRepositorySql.
  Evidence: ``

- [x] **TDD-51** — Container-linked sign creation via left-click+sneak
  References: REQ-012
  Tag: TDD
  Description: Failing test: player left-clicks wall sign attached to container while sneaking inside owned stall → CreateShopMenu opens. Implement ShopCreateListener. Red before listener exists.
  Evidence: ``

- [x] **TDD-52** — PurchaseMenu GUI (IFramework, right-click trade)
  References: REQ-013, REQ-014
  Tag: TDD
  Description: Failing test: right-click registered shop sign → PurchaseMenu opens showing item, price, stock. Implement PurchaseMenu (ChestGui) + ShopInteractListener routing.
  Evidence: ``

- [x] **TDD-53** — Real inventory trade from container
  References: REQ-013, REQ-017
  Tag: TDD
  Description: Failing test: BUY/SELL trade takes item from container inventory (not virtual), updates container on success. Implement ShopTradeService replacement using container items.
  Evidence: ``

- [x] **TDD-54** — Sign and container break protection
  References: REQ-015
  Tag: TDD
  Description: Failing test: breaking a shop sign → cancelled + owner gets edit menu. Breaking a linked container → all linked shops deleted. Implement BlockProtectionListener.
  Evidence: ``

- [x] **TDD-55** — Explosion cleanup
  References: REQ-016
  Tag: TDD
  Description: Failing test: EntityExplodeEvent destroys shop containers → shops cleaned up. Implement ExplodeCleanupListener.
  Evidence: ``

- [x] **TDD-56** — Container stock refresh on inventory change
  References: REQ-017
  Tag: TDD
  Description: Failing test: InventoryClickEvent in linked container → sign text refreshes with trade count. Implement ContainerStockListener.
  Evidence: ``

- [x] **TDD-57** — Trust management GUI
  References: REQ-018
  Tag: TDD
  Description: Failing test: owner opens trust menu → can add/remove trusted UUIDs. Implement TrustManageMenu.
  Evidence: ``

- [x] **TDD-58** — Hopper control
  References: REQ-019
  Tag: TDD
  Description: Failing test: hopper attempting to insert/extract from container with hopperAllowIn/Out=false is blocked. Implement HopperControlListener.
  Evidence: ``

- [x] **TDD-59** — Shop freezing
  References: REQ-023
  Tag: TDD
  Description: Failing test: frozen shop rejects all trades, shows frozen message. Implement freeze toggle in ShopEditMenu.
  Evidence: ``

- [x] **TDD-60** — Bedrock Cumulus menus for create/purchase/edit
  References: REQ-011, REQ-012, REQ-013
  Tag: TDD
  Description: Failing test: Bedrock player creates/purchases/edits shop → Cumulus form used. Implement BedrockCreateShopMenu, BedrockPurchaseMenu, BedrockShopEditMenu extending BaseBedrockMenu.
  Evidence: ``

---

## Milestone M6 — Guild integration & event emission

References: REQ-024 through REQ-027

### TDD tasks

- [x] **TDD-70** — Add guild_id + creator_id to shop_items (V005 migration)
  References: REQ-024, docs/db-schema.md
  Tag: TDD
  Description: Failing test: V005 migration adds guild_id (VARCHAR(36), nullable) and creator_id (VARCHAR(36), nullable) columns to shop_items. ShopRepositorySql.findById returns Shop with guildId/creatorId populated. Confirm red.
  Evidence: `V005__shop_guild.sql created, Shop.guildId/creatorId added, all 235 tests pass`

- [x] **TDD-71** — ShopRepositorySql guild queries
  References: REQ-024
  Tag: TDD
  Description: Failing test: `findByGuildId(guildId)` returns all shops owned by a guild; `setGuildOwnership(shopId, guildId, creatorId)` updates guild_id and creator_id; `removeGuildOwnership(shopId)` clears them. Confirm red.
  Evidence: `ShopRepository + ShopRepositorySql extended, 3 tests added, all pass`

- [x] **TDD-72** — Fire ShopCreatedEvent and ShopDeletedEvent
  References: REQ-026
  Tag: TDD
  Description: Failing test: ShopCreateListener creates shop → Bukkit event `net.badgersmc.em.events.ShopCreatedEvent` fired with owner UUID. Shop deletion (break, inventory break) → `ShopDeletedEvent` fired. Confirm red. Event classes in `net.badgersmc.em.events` package with matching fields.
  Evidence: ``

- [x] **TDD-73** — Fire PostShopTransactionEvent
  References: REQ-027
  Tag: TDD
  Description: Failing test: ContainerTradeService executes BUY trade → Bukkit event `net.badgersmc.em.events.PostShopTransactionEvent` fired with buyer Player, landlordId UUID, item ItemStack, quantity int, pricePaid double. Confirm red.
  Evidence: `ContainerTradeService fires PostShopTransactionEvent after BUY/SELL, 235 tests pass`

- [x] **TDD-74** — Fire ShopStockDepletedEvent
  References: REQ-026
  Tag: TDD
  Description: Failing test: ContainerStockListener detects stock reached 0 in linked inventory → Bukkit event `net.badgersmc.em.events.ShopStockDepletedEvent` fired with owner UUID. Confirm red.
  Evidence: `ContainerStockListener fires ShopStockDepletedEvent when stock=0, tests pass`

- [x] **TDD-75** — Guild income routing in ContainerTradeService
  References: REQ-025
  Tag: TDD
  Description: Failing test: ContainerTradeService completes BUY on guild-owned shop → Vault withdraw from buyer, deposit to GuildVaultService (not player Vault). Player-owned shop still routes to player Vault. Confirm red. GuildVaultService is a provided interface via LumaGuildsHook.
  Evidence: `ContainerTradeService routes guild shop income to GuildProvider, 5 new tests`

- [x] **TDD-76** — Shop guild registration service
  References: REQ-024
  Tag: TDD
  Description: Failing test: `ShopGuildService.registerGuildShop(shopId, guildId, playerId)` sets guild ownership and returns updated Shop. Duplicate registration returns failure. Confirm red.
  Evidence: `ShopGuildService created with 4 operations, 11 tests, all pass`

- [x] **TDD-77** — Mass auction launch service
  References: REQ-028
  Tag: TDD
  Description: `AuctionLifecycleService.startMassAuction(startingBid, durationStr)` iterates `stallRepository.byState(UNOWNED)`, creates one OPEN auction per stall sharing `startAt`/`endAt`, transitions stall to `AUCTIONING`, skips stalls with existing open auction, returns `MassAuctionReport(created, skipped, errors, auctionIds)`. Validates startingBid + duration; returns `AuctionResult.Failure` on bad input. `settleExpired` reverts AUCTIONING+NONE-owner stalls to UNOWNED when auction closes with no bid.
  Evidence: `src/main/kotlin/net/badgersmc/em/application/AuctionLifecycleService.kt:startMassAuction`

- [x] **TDD-78** — Live auction browser GUI
  References: REQ-029
  Tag: TDD
  Description: `AuctionBrowserMenu` (IFramework ChestGui, 6 rows). Top 5 rows = `PaginatedPane` of every `auctions.allOpen()` sorted by current `SortMode`. Bottom row = prev / sort cycle / page indicator / next / close. `BukkitTask` re-renders contents every 20 ticks while `player.openInventory.topInventory == gui.inventory`; cancels on close. Sort modes: HIGHEST_BID, LOWEST_BID, ENDING_SOON, ENDING_LATEST. `/em auctions` subcommand opens menu (permission `enthusiamarket.auction.list`).
  Evidence: `src/main/kotlin/net/badgersmc/em/interaction/gui/AuctionBrowserMenu.kt`, `src/main/kotlin/net/badgersmc/em/infrastructure/commands/AdminCommands.kt:auctionsBrowse`

## Phase 5 — ARM-inspired features (in progress)

### Completed tasks

- [x] **TDD-200** — Stall member roster domain model
  References: REQ-200, REQ-201
  Tag: TDD
  Description: Add `members: Set<UUID>` and `maxMembers: Int` to the `Stall` aggregate. Operations: `addMember(uuid): Stall`, `removeMember(uuid): Stall`, both pure and total. Reject `addMember` when `maxMembers >= 0 && members.size >= maxMembers`. Persist via new columns on the stall table (migration `V008__stall_members.sql`). Failing test asserts maxMembers cap rejection.
  Evidence: docs/requirements.md REQ-200 (per-stall member set distinct from owner, persisted), REQ-201 (configurable maxMembers, -1 = unlimited, reject overflow); src/main/kotlin/net/badgersmc/em/domain/stall/Stall.kt (existing data class — extend with default-valued fields to keep call sites compiling); src/main/kotlin/net/badgersmc/em/infrastructure/persistence/StallRepositorySql.kt (JDBC persistence pattern to extend); src/main/resources/migrations/V007__shop_constraints.sql (last migration — V008 is next); existing test src/test/kotlin/net/badgersmc/em/domain/stall/StallTest.kt (asserts/require pattern); java.util.UUID; kotlin.test.assertEquals, assertFailsWith, assertTrue, assertFalse.

- [x] **TDD-201** — Stall member commands
  References: REQ-202, REQ-203
  Tag: TDD
  Description: `/em stall members add|remove|list <stall> [player]` in AdminCommands (player-callable on own stalls). On mutation, sync to WorldGuard region's member set via a new `RegionMemberSync` infrastructure port. Failing test: command rejected for non-owner; accepted for owner; WG sync invoked.
  Evidence: docs/requirements.md REQ-202 (member commands sync to WG + persist), REQ-203 (member grants WG build/interact via region membership); src/main/kotlin/net/badgersmc/em/infrastructure/worldguard/WorldGuardRegionProvider.kt (WG adapter pattern: WorldGuard.getInstance().platform.regionContainer + BukkitAdapter.adapt(world)); src/main/kotlin/net/badgersmc/em/domain/stall/Stall.kt addMember/removeMember from TDD-200; com.sk89q.worldguard.protection.regions.ProtectedRegion getMembers; com.sk89q.worldguard.domains.DefaultDomain addPlayer/removePlayer; src/main/kotlin/net/badgersmc/em/infrastructure/commands/AdminCommands.kt (existing @Subcommand pattern); src/test/kotlin/net/badgersmc/em/infrastructure/commands/AdminCommandsTest.kt (MockK ctor-injection pattern); io.mockk.{mockk,every,verify,confirmVerified}.

- [x] **Audit M11** — Guild-stall rent collection (guild bank charge + grace/eviction; extension draws the bank)
  References: audit finding M11
  Tag: TDD
  Description: Collect rent on GUILD-owned stalls from the guild bank. RentCollectionService now branches charge by owner type (SOLO→economy, GUILD→bank). StallRentExtensionService.extend branches charge + refund. 3 new RentCollectionServiceTest + new StallRentExtensionServiceTest with guild cases. SOLO behavior unchanged.
  Evidence: docs/superpowers/specs/2026-06-04-guild-rent-collection-design.md; RentCollectionService.kt processStall; StallRentExtensionService.kt extend; RentCollectionServiceTest.kt; StallRentExtensionServiceTest.kt.

### Pending tasks

- [x] **TDD-210** — Limit group config + resolution
  References: REQ-210, REQ-211, REQ-213
  Tag: TDD
  Description: Add `limits.<name>` block to `EnthusiaMarketConfig` (named groups with `total: Int` + `regionkinds: Map<String, Int>`). New `LimitResolutionService` resolves a player's effective limits by combining every `enthusiamarket.limit.<name>` permission they hold (best value wins per key). Admin bypass via `enthusiamarket.admin.bypasslimit`. Failing tests cover: single group, multi-group merge, admin bypass.
  Evidence: docs/requirements.md REQ-210 (limits.<name>.{total, regionkinds}; -1 = unlimited), REQ-211 (best value per dimension across permission-held groups), REQ-213 (enthusiamarket.admin.bypasslimit grants unlimited); src/main/kotlin/net/badgersmc/em/config/EnthusiaMarketConfig.kt (existing nested-class config pattern); kaml-jvm supports Map<String, Pojo> via Nexus ConfigManager; existing infrastructure permission pattern src/main/kotlin/net/badgersmc/em/infrastructure/listeners/ShopCreateListener.kt:113 (player.hasPermission); new PermissionChecker port needed to keep LimitResolutionService out of the Bukkit dependency cone; io.mockk.{mockk,every,verify}; org.junit.jupiter.api.Test, kotlin.test.assertEquals.

- [x] **TDD-211** — Limit enforcement on stall claim
  References: REQ-212
  Tag: TDD
  Description: Gate stall acquisition paths (auction settlement, sell-offer purchase, `/em setowner`) on `LimitResolutionService.canClaim(player, stall)`. Reject with translated lang message `limits.exceeded`. Failing test: player at total cap rejected; player at kind cap rejected; admin always accepted.
  Evidence: docs/requirements.md REQ-212; src/main/kotlin/net/badgersmc/em/application/AuctionLifecycleService.kt settleWithWinner at lines 307-329 (settlement entry — limit gate goes BEFORE economy.withdraw to avoid charging on rejection); LimitResolutionService.canClaim/ClaimDecision from TDD-210; existing no-bid branch (lines 282-296) is the right shape to fall through to on rejection (revert AUCTIONING→UNOWNED, close auction without paying). Sell-offer and /em setowner gates deferred: SellOfferService lands in TDD-261; no `setowner` subcommand exists in AdminCommands today. Region kind isn't a Stall field yet (lands with TDD-220) so settlement uses `kind = "default"` for now. io.mockk.{mockk,every,verify,confirmVerified}; org.junit.jupiter.api.Test; kotlin.test.{assertEquals,assertIs}.

- [ ] **TDD-220** — Entity limit group domain
  References: REQ-220, REQ-222
  Tag: TDD
  Description: New `EntityLimitGroup` value object: per-`EntityType` cap + total cap + extras. Attach to `RegionKind`. New `entitylimits.yml` resource + config-load path. Per-stall override stored on `Stall` (`extraEntities`, `extraTotal`). Failing test: group lookup by region kind name; per-stall override merged correctly.
  Evidence: ``

- [ ] **TDD-221** — Entity limit enforcement listener
  References: REQ-221
  Tag: TDD
  Description: `EntityLimitListener` handles `CreatureSpawnEvent`, `EntityPlaceEvent`, `HangingPlaceEvent`. Looks up enclosing stall via WorldGuard, checks against `EntityLimitGroup` count of existing entities, cancels event when over cap. Failing test (MockBukkit): spawn at cap → cancelled; spawn under cap → allowed.
  Evidence: ``

- [x] **TDD-230** — Region info card (command only)
  References: REQ-230
  Tag: TDD
  Description: `/em stall info <stall>` subcommand renders multi-line MiniMessage info card via new lang keys `stall.info.*`.
  Evidence: ``
  Note: REQ-231 sign-click info routing deferred — PurchaseSign has no kind discriminator; revisit post-release.

- [x] **TDD-240** — Particle border outline
  References: REQ-240, REQ-241
  Tag: TDD
  Description: New `ParticleBorderService` (`@Component`). Tracks active outlines as `(player, stall, expiresAt)` triples. Bukkit repeat task at 4-tick interval traces WorldGuard region's bounding box with `Particle.END_ROD` visible only to the requesting player. Hard cap of `particles.maxPerTick` (default 200) — degrade by widening spacing rather than dropping outlines. Failing test: outline added/removed; particle count bound respected.
  Evidence: ``

- [x] **TDD-250** — Stall purchase sign domain
  References: REQ-250, REQ-253
  Tag: TDD
  Description: Domain type `PurchaseSign(stallId, world, x, y, z, kind: BUY|RENT|EXTEND|INFO)`. New `PurchaseSignRepository` port + JDBC impl. Migration `V009__purchase_signs.sql`. Domain operations: render text for current stall state. Failing test: sign render output matches expected lang template per stall state.
  Evidence: ``

- [x] **TDD-251** — Sign creation listener
  References: REQ-251
  Tag: TDD
  Description: `SignChangeEvent` handler: when line 1 == config trigger token and line 2 names an existing stall, register a `PurchaseSign` and re-render lines from lang template. Permission `enthusiamarket.sign.create` required. Failing test: valid sign → persisted + lines overwritten; invalid stall name → rejected with player message.
  Evidence: ``

- [x] **TDD-252** — Sign auto-refresh on state change
  References: REQ-252
  Tag: TDD
  Description: Emit a new `StallStateChangedEvent` from `AuctionLifecycleService.settleWithWinner`, `RentCollectionService.evict`, and `SellOfferService.complete`. Listener `PurchaseSignRefreshListener` finds all signs bound to the stall and re-renders within one tick (uses NexusScheduler.runOnMain). Failing test: state change fires event; signs in repo are re-rendered.
  Evidence: ``

- [x] **TDD-253** — Sign click action
  References: REQ-250
  Tag: TDD
  Description: `PlayerInteractEvent` handler routes right-clicks on registered purchase signs to the appropriate flow: `BUY` → trigger sell-offer purchase or auction bid menu; `RENT`/`EXTEND` → invoke RentService extension; `INFO` → display REQ-230 card. Failing test: click on BUY sign with open offer → SellOfferService.purchase invoked.
  Evidence: ``

- [x] **TDD-260** — Sell offer domain
  References: REQ-260, REQ-263
  Tag: TDD
  Description: New domain types `SellOffer(stallId, sellerUuid, price, createdAt)` + `SellOfferRepository`. Migration `V009__sell_offers.sql`. Service `SellOfferService.create(stallId, seller, price)`: rejects when stall has open auction (REQ-263); rejects when seller is not the owner; persists offer; fires `SellOfferCreatedEvent`. Failing test: each rejection path + happy path.
  Evidence: docs/requirements.md REQ-260 (owner creates public offer), REQ-263 (mutex with auction both directions); src/main/kotlin/net/badgersmc/em/domain/auction/AuctionRepository.kt (repo interface shape); src/main/kotlin/net/badgersmc/em/domain/stall/Stall.kt canManage for auth gate; src/main/kotlin/net/badgersmc/em/events/ShopCreatedEvent.kt (Bukkit Event pattern, HandlerList); io.mockk.{mockk,every,verify,confirmVerified}; using V009__sell_offers.sql since V008 is taken by feat/arm-port-member-roster PR #9.

- [x] **TDD-261** — Sell offer acceptance
  References: REQ-261, REQ-264
  Tag: TDD
  Description: `SellOfferService.purchase(stallId, buyer)`: withdraws `price * (1 + taxPct)` from buyer via EconomyProvider, deposits `price` to seller, deposits `price * taxPct` to tax destination (config: `shop.taxDestination`, default `system` = no-op sink), reassigns ownership, marks offer closed. All within a single transactional boundary; rolls back on any failure. Failing test: buyer balance insufficient → rejected; happy path → balances + ownership all updated.
  Evidence: docs/requirements.md REQ-261, REQ-264; src/main/kotlin/net/badgersmc/em/application/AuctionLifecycleService.kt settleWithWinner (existing withdraw→save→deposit ordering as compensating-actions pattern); src/main/kotlin/net/badgersmc/em/domain/ports/EconomyProvider.kt; tax routing: parse a UUID from config.shop.taxDestination or treat as system sink (no deposit) when value is "system" or invalid UUID — same compromise EM's existing tax flow uses.

- [x] **TDD-262** — Sell offer commands + cancellation
  References: REQ-260, REQ-262
  Tag: TDD
  Description: Player commands `/em stall offer <price>`, `/em stall offer cancel`, `/em stall buy <stall>`. Listed in `/em stall info` output (REQ-230). Failing test: cancel by non-owner rejected; cancel by owner closes offer.
  Evidence: docs/requirements.md REQ-260, REQ-262; src/main/kotlin/net/badgersmc/em/infrastructure/commands/AdminCommands.kt @Subcommand("stall ...") pattern; reverse mutex enforcement on AuctionLifecycleService.createAuction needs new SellOfferRepository dep (constructor sites in test require update; relaxed-mockk default keeps existing tests untouched).

- [x] **TDD-270** — Schematic capture on first claim
  References: REQ-270, REQ-273, REQ-274
  Tag: TDD
  Description: New `SchematicService` (`@Component`) with WE/FAWE adapter selection at construction time. `capture(stallId, region): Result` saves to `plugins/EnthusiaMarket/schematics/<stallId>.schem`. Hooked from `AuctionLifecycleService.settleWithWinner` BEFORE persisting ownership change. On failure: abort transition + refund + fire `SchematicCaptureFailedEvent`. Honour `schematics.enabled: false` (no-op). Failing test (with FAWE mock): capture invoked once per stall lifetime; capture failure aborts and refunds.
  Evidence: Domain port src/main/kotlin/net/badgersmc/em/domain/ports/SchematicService.kt (Result Success/Disabled/Failure; capture/restore; Disabled no-op object — no WE/Bukkit types crossing the boundary). Application hook src/main/kotlin/net/badgersmc/em/application/AuctionLifecycleService.kt settleWithWinner lines 384-409: capture runs AFTER economy.withdraw, BEFORE awardTo/save; on Result.Failure → refund (economy.deposit), revert AUCTIONING→UNOWNED, close auction, fireCaptureFailed, return; gated on config.schematics.enabled (REQ-273). fireCaptureFailed helper (~line 483) mirrors fireStateChanged. Event src/main/kotlin/net/badgersmc/em/events/SchematicCaptureFailedEvent.kt. Infra adapter src/main/kotlin/net/badgersmc/em/infrastructure/worldguard/WorldEditSchematicAdapter.kt (@Component, injects Plugin+EnthusiaMarketConfig; WG RegionContainer → cuboid bounds → ForwardExtentCopy into BlockArrayClipboard → nexus WorldEditAdapter.saveSchematic; idempotent skip when file exists per REQ-270; restore pastes via ClipboardHolder, async via BukkitRunnable when WorldEditAdapter.isFawePresent else inline — REQ-272). Config block EnthusiaMarketConfig.Schematics (enabled, directory). Tests src/test/kotlin/net/badgersmc/em/application/AuctionLifecycleSchematicTest.kt (3 tests: capture-before-award via verifyOrder + exactly-once; capture-failure refunds winner 150L & never saves winner ownership; disabled skips capture). Full suite green.

- [x] **TDD-271** — Schematic restore on unclaim
  References: REQ-271, REQ-272
  Tag: TDD
  Description: `SchematicService.restore(stallId, region): Result` pastes the stored schematic. Hooked from rent-eviction, sell-offer-completion (only when going UNOWNED), and `/em stall reset <id>`. FAWE path runs async on the WE worker pool; non-FAWE path runs sync on main thread. Failing test: restore called → region contents replaced.
  Evidence: `src/main/kotlin/net/badgersmc/em/application/RentCollectionService.kt` (5th ctor param schematics defaulted to SchematicService.Disabled; restore called after clearOwnersAndMembers in the GRACE→UNOWNED evict branch, gated on config.schematics.enabled, failure logged not rethrown per REQ-273); voluntary sellback — src/main/kotlin/net/badgersmc/em/application/StallSellbackService.kt (7th ctor param schematics; restore replaces the old TDD-271 TODO after fireStateChanged, best-effort). Tests src/test/kotlin/net/badgersmc/em/application/SchematicRestoreTest.kt (4): eviction restores stall_02; eviction skips restore when disabled; sellback restores stall_01; sellback skips restore when disabled. Full suite green. Deferred (no current code path): `/em stall reset` admin subcommand and lease-expiry transition do not exist yet — wire restore there when those tasks land.

- [x] **TDD-280** — RegionProvisioner port + WG adapter
  References: REQ-270 (replaces ARM flag set), REQ-271, REQ-272
  Tag: TDD
  Description: New domain port `RegionProvisioner.provision(world, regionId, priority): Boolean`. WG infra adapter `WorldGuardRegionProvisioner` stamps priority + core build flags (BUILD, CHEST_ACCESS, BLOCK_PLACE, BLOCK_BREAK, RIDE scoped to MEMBERS), USE to ALL, plus decoration flags (ITEM_FRAME_ROTATE, INTERACT scoped to MEMBERS). All flag constants verified against real WG 7.0.9 jar; see plan §CONFIRMED API SYMBOLS.
  Evidence: src/main/kotlin/net/badgersmc/em/domain/ports/RegionProvisioner.kt (port interface, idempotent); src/main/kotlin/net/badgersmc/em/infrastructure/worldguard/WorldGuardRegionProvisioner.kt (@Component, WG adapter, 8 flag writes per region); compileKotlin green; all 6 WG flag constants resolve.

- [x] **TDD-281** — Import wiring of region provisioning
  References: REQ-270, REQ-273
  Tag: TDD
  Description: `ImportStallsService` gains `provisioner: RegionProvisioner` + `stallPriority: Int` constructor params. Calls `provisioner.provision` on every matched region (idempotent) before create/skip decision. Result gains `provisioned: Int` field. Lang message `admin.import.result` reports provisioned count. `stallPriority` registered as DI bean in `EnthusiaMarket.onEnable`.
  Evidence: src/main/kotlin/net/badgersmc/em/application/ImportStallsService.kt (4 new params + provision loop); src/test/kotlin/net/badgersmc/em/application/ImportStallsServiceTest.kt (4 tests, all pass); src/main/kotlin/net/badgersmc/em/EnthusiaMarket.kt (stallPriority bean registration); src/main/resources/lang/en_US.yml (provisioned in result msg); src/main/kotlin/net/badgersmc/em/infrastructure/commands/AdminCommands.kt (provisioned pair passed to msg); full verify green (detekt 0, 297 tests, shadowJar).

### INFRA tasks

- [x] **INFRA-20** — Schematics + entitylimits resource files
  References: REQ-220, REQ-270
  Tag: INFRA
  Description: Ship `src/main/resources/entitylimits.yml` with default groups (`default`, `shop`, `farm`) and ensure `plugins/EnthusiaMarket/schematics/` is created on plugin enable. Update `EnthusiaMarketConfig` with a `schematics` block (`enabled`, `directory`) and a `particles` block (`enabled`, `maxPerTick`).
  Evidence: src/main/resources/entitylimits.yml ships `default`/`shop`/`farm` groups with per-entity caps + `_total` (REQ-220). EnthusiaMarket.kt onEnable (after cfg read): creates `File(dataFolder, cfg.schematics.directory)` so the first capture never fails on a missing folder, and `saveResource("entitylimits.yml", false)` on first run (never overwrites local edits). EnthusiaMarketConfig.kt: `schematics` block (enabled, directory) shipped with TDD-270; added `particles` block (enabled, maxPerTick). compileKotlin green.

- [x] **INFRA-21** — WorldEdit + FAWE compile deps
  References: REQ-272
  Tag: INFRA
  Description: Add `compileOnly("com.sk89q.worldedit:worldedit-bukkit:7.3.0")` and `compileOnly("com.fastasyncworldedit:FastAsyncWorldEdit-Bukkit:2.11.0")` to `build.gradle.kts`. Add corresponding `paper-plugin.yml` softdepends. Document in `docs/tech-stack.md`.
  Evidence: build.gradle.kts lines 42-45 (compileOnly + testImplementation for worldedit-bukkit 7.3.0 and FastAsyncWorldEdit-Bukkit 2.11.0) + line 21 FAWE maven repo + line 74 nexus-worldedit v2.2.1. paper-plugin.yml dependencies.server: WorldEdit + FastAsyncWorldEdit softdepends (load BEFORE, required false, join-classpath true). docs/tech-stack.md §3: added worldedit-bukkit, FastAsyncWorldEdit-Bukkit, nexus-worldedit rows + corrected nexus coords to v2.2.1; §4: added WE 7.3.0 clipboard/schematic API schema row.

### INFRA tasks (existing)

- [x] **INFRA-11** — EM event classes for external integration
  References: REQ-026, REQ-027
  Tag: INFRA
  Description: Create Bukkit event classes under `net.badgersmc.em.events`: ShopCreatedEvent(UUID ownerId), ShopDeletedEvent(UUID ownerId), ShopStockDepletedEvent(UUID ownerId), PostShopTransactionEvent(Player buyer, UUID landlordId, ItemStack item, int quantity, double pricePaid). All extend Event with static HandlerList.
  Evidence: ``

---

## Post-release backlog (deferred — NOT in the next-week release)

- [ ] **TDD-290 — Emergency auction on grace expiry**
  References: REQ-280 (DRAFT), REQ-271, REQ-004, REQ-009
  Tag: TDD
  Description: Replace the direct GRACE→UNOWNED eviction in `RentCollectionService.processStall`
  with a transition to `EMERGENCY_AUCTIONING` that opens a system auction for the stall's
  ownership (reuse `AuctionLifecycleService`). On settlement: high bidder → awarded; no bids →
  UNOWNED. Fire the schematic restore (REQ-271) when the emergency auction is **created** so the
  stall is auctioned clean (confirmed intent 2026-06-01). Wire the currently-dead
  `EMERGENCY_AUCTIONING` (and clarify `RE_AUCTIONING`) `StallState` values — they exist in the
  enum and are handled defensively in switches, but nothing transitions into them today.
  Brainstorm/spec REQ-280 out of DRAFT first (open questions: no-bid reset, RE_ vs EMERGENCY_
  split). Current release behaviour: grace expiry evicts directly + resets immediately.
  Evidence: ``

---

## Task authoring rules

1. Every task has exactly ONE tag (`TDD`, `DOC`, or `INFRA`).
2. `References:` cites at least one REQ-ID from `requirements.md`. If the REQ doesn't exist, run `/spear:spec` first.
3. `Evidence:` starts empty (```). It must be filled before any skill past `spec-done` will run (REQ-030). Each line is a verified source (e.g. `context7:react@19/useEffect`, `src/domain/Order.kt:42`, `docs/implementation.md#3.1`).
4. Task size ceiling: ~1500 tokens of full briefing. If larger, split.
5. A task MUST be achievable by a single SPEAR cycle (`spec → prove → engine → arch → refine` for TDD; `spec → arch → refine` for DOC/INFRA).
6. Mark state as work proceeds: `[~]` when entering `spec`; `[x]` only when `/spear:refine` has cleared state to `idle`.

- [x] ItemShops parity SP1 — /shop management commands (list/edit/trust/untrust/delete/breakdelete)
- [x] ItemShops parity SP2 — /shop search (searchEnabled opt-in, results GUI with live stock)
- [x] ItemShops parity SP5 — admin tooling (/shop admin view/info/remove/fix/breakothers + search teleport)
- [x] ItemShops parity SP6 — misc/integration (transaction log + /shop history, owner notifications, PAPI placeholders, sign-click info card)
- [x] ItemShops parity SP3 — barter / profits vault (TRADE sign direction, ShopVault, per-owner item vault, /shopvault)
- [x] ItemShops parity SP4 — limits + market regions (no-group=unlimited fix, buyout gate, real stall.kind, /em limit, bypass node)

## Audit 2026-06-09 — runtime wiring fixes (see docs/audits/EM-AUDIT-2026-06-09-runtime-wiring.md)

- [x] W-1 `INFRA` — annotate all Bukkit listeners with nexus `@Listener` (9 were never registered under lazy DI); guarded by `architecture/ListenerWiringTest`
- [x] W-2 `INFRA` — eagerly `getBean` RentScheduler + AuctionScheduler in onEnable (rent collection and auction settlement never ran)
- [x] W-3 `INFRA` — delete dead legacy sign-trade path (REQ-005/006 superseded): SignInteractListener, ShopTradeService, ItemProvider, ShopSign, SignRepository(+Sql)
- [x] M-2 `TDD` — insolvent auction winner: close + revert instead of throwing (was: infinite re-settle every scheduler tick)
- [x] M-3 `TDD` — portable UPDATE-then-INSERT upserts in ShopVaultRepositorySql + GuildTradePolicyRepositorySql (SQLite-only syntax broke the mariadb config); guarded by `architecture/SqlPortabilityTest`
- [x] M-4 `TDD` — eviction (rent default + /em evict) wipes bound shops, parity with sellback
- [x] N-1 `TDD` — lenient guild_id/creator_id parsing in ShopRepositorySql.mapRow

---

## Stall fixes 2026-06-15 (player report) — REQ-284..288 + flat-rent config

Player-reported stall issues. Triage: #1 unlimited stalls = config default; #2 $1 rent = formula-on-cheap-stalls (switching to flat); #3 pistons = missing WG flag (bug); #4 timer = static sign + cheap rent; #5 infinite extend = no cap; #6 no numbers = UX.

- [x] **ST-1** — default stall limit when player has no limit group (REQ-284)
  References: REQ-284, src/main/kotlin/net/badgersmc/em/application/LimitResolutionService.kt:50-68, src/main/kotlin/net/badgersmc/em/config/EnthusiaMarketConfig.kt
  Tag: TDD
  Description: Add config `limits` default (e.g. `EnthusiaMarketConfig` field `defaultStallLimit: Int = -1`).
  In `LimitResolutionService.effectiveLimits`, when no group matches, return `EffectiveLimits(total =
  config.defaultStallLimit, ...)` instead of UNLIMITED. -1 preserves today's behavior; live config sets 1.
  Failing test first: no-group player with defaultStallLimit=1 → canClaim rejects the 2nd stall; -1 → unlimited.
  Evidence:
  ```
  EnthusiaMarketConfig.kt:94-100 (added defaultStallLimit: Int = -1)
  LimitResolutionService.kt:65-68 (no-group branch returns config.defaultStallLimit, not UNLIMITED)
  LimitResolutionServiceTest.kt (new test red→green; 11 existing no-group=unlimited tests still pass with -1 default — no new imports)
  full suite: 469 tests, 0 failures
  ```

- [x] **ST-2** — deny pistons in stall regions (REQ-285) [existing stalls: run /em import to re-provision]
  References: REQ-285, src/main/kotlin/net/badgersmc/em/infrastructure/worldguard/WorldGuardRegionProvisioner.kt:52-69
  Tag: INFRA
  Description: In `applyFlags`, set `region.setFlag(Flags.PISTONS, StateFlag.State.DENY)`. Provide a re-provision
  path so existing stalls get the flag (check for an existing `/em rg resync`/reprovision admin command; reuse it).
  Confirm build green. (Existing stalls need a one-time reprovision after deploy.)
  Evidence: ``

- [x] **ST-3** — cap rent pre-payment (REQ-286)
  References: REQ-286, src/main/kotlin/net/badgersmc/em/application/StallRentExtensionService.kt:44-112, EnthusiaMarketConfig
  Tag: TDD
  Description: Add config `rent.maxPrepaidPeriods: Int` (e.g. 7; <=0 = unlimited). In `extend`, before charging,
  reject when `nextRentAt` is already >= now + maxPrepaidPeriods*interval with `Result.Rejected`. Failing test
  first: extend rejected once cap reached; allowed below cap; unlimited when config <=0.
  Evidence: ``

- [x] **ST-4** — periodic purchase-sign re-render (REQ-287)
  References: REQ-287, src/main/kotlin/net/badgersmc/em/application/PurchaseSignRenderer.kt, src/main/kotlin/net/badgersmc/em/EnthusiaMarket.kt, existing PurchaseSignRefreshListener
  Tag: INFRA
  Description: Schedule a repeating task (NexusScheduler/Bukkit) that re-renders purchase signs for OWNED/GRACE
  stalls on a fixed interval (e.g. every 60s) so the countdown visibly updates. Reuse the existing sign-render
  path. Interval configurable; skip if no owned stalls. Confirm build green.
  Evidence: ``

- [x] **ST-5** — show stall identifier on purchase + info (REQ-288)
  References: REQ-288, src/main/kotlin/net/badgersmc/em/application/StallBuyoutService.kt, src/main/kotlin/net/badgersmc/em/application/PurchaseSignRenderer.kt, src/main/kotlin/net/badgersmc/em/infrastructure/i18n (lang keys)
  Tag: TDD
  Description: Surface `stall.id.value` in the purchase-confirmation message and the purchase-sign owned lines
  (and `/em stall info` if not already). Pure formatting where testable; lang-key additions for messages.
  Failing test first on whatever pure formatter is introduced (e.g. a stall-label helper), else minimal.
  Evidence: ``

- [x] **ST-7** — `/em rent resync` so config rent reaches existing stalls (REQ-003)
  References: REQ-003, REQ-022, ImportStallsService.kt:28-41 (terms snapshotted per-stall, import skips existing), RentCollectionService.kt:105
  Tag: TDD
  Description: Rent terms are stored per-stall at import, so flipping config to flat does NOT reach existing
  stalls (the actual complaint). Added RentTermsResyncService.resync() + `/em rent resync` admin command.
  TDD on the service. Deploy seq: set config flat → `/em rent resync`.
  Evidence:
  ```
  RentTermsResyncService.kt + RentTermsResyncServiceTest.kt (red→green: 2 changed, 1 skipped)
  AdminCommands.kt (+rentResync, @Subcommand("rent resync")); lang admin.rent.resync.result; AdminCommandsTest ctor calls +1 mock
  full suite 468 tests, 0 failures
  ```

- [ ] **ST-6** — flat rent config (#2, REQ-003) — LIVE CONFIG, not code (needs ST-7 `/em rent resync` to reach existing stalls)
  References: REQ-003, plugins/EnthusiaMarket/enthusiamarket.yaml (remote)
  Tag: INFRA
  Description: Set live config `rent.mode: flat`, `rent.flatAmount: 100`. THEN run `/em rent resync` (ST-7) so
  existing stalls adopt the new terms — config alone only affects newly-imported stalls. Deploy-time step.
  Evidence: ``

## Feature 2026-06-15 — /shop search item tab-completion (REQ-283)

`/shop search <item>` takes a raw String with no suggestions. Add Brigadier tab-completion of item
material names via nexus-paper's `@Suggests` + a named `SuggestionProvider`. Layer split: the
prefix-match is pure (stdlib, application, TDD-able); the item-material name source (`Material.entries`
filtered by `isItem`) and provider wiring live in infrastructure (Bukkit-coupled).

- [x] **TC-1** — pure case-insensitive prefix filter for suggestions
  References: REQ-283, implementation.md §2 (application may use domain + stdlib only — no org.bukkit)
  Tag: TDD
  Description: Add `application/MaterialSuggestions` with a pure `matching(candidates: List<String>,
  typed: String): List<String>` — returns candidates whose name starts with `typed` case-insensitively,
  preserving input order, full list when `typed` is blank. No Bukkit import (arch denylist). Failing
  test first: prefix match, case-insensitivity, blank-returns-all, no-match-returns-empty.
  Evidence:
  ```
  docs/implementation.md §2 (application layer: domain + Kotlin stdlib only; MaterialSuggestions operates on List<String>, no org.bukkit)
  src/test/kotlin/net/badgersmc/em/domain/stall/StallTest.kt:1-13 (kotlin.test conventions: @Test, assertEquals)
  Kotlin stdlib: String.startsWith(prefix, ignoreCase), List.filter
  test imports: net.badgersmc.em.application.MaterialSuggestions ; kotlin.test.Test ; kotlin.test.assertEquals
  impl imports: (none — stdlib only)
  ```

- [x] **TC-2** — wire @Suggests provider for /shop search
  References: REQ-283, src/main/kotlin/net/badgersmc/em/infrastructure/commands/ShopCommands.kt, src/main/kotlin/net/badgersmc/em/EnthusiaMarket.kt
  Tag: INFRA
  Description: Annotate the `query` param of `ShopCommands.search` with
  `@net.badgersmc.nexus.paper.commands.annotations.Suggests("itemMaterials")`. In `onEnable`, build the
  item-material name list once (`org.bukkit.Material.entries.filter { it.isItem }.map { it.name }`) and
  pass `suggestionProviders = mapOf("itemMaterials" to SuggestionProvider { ctx, builder ->
  MaterialSuggestions.matching(names, builder.remaining).forEach(builder::suggest); builder.buildFuture() })`
  to `ctx.registerPaperCommands(...)`. Confirm the build + existing command tests stay green.
  Evidence:
  ```
  src/main/kotlin/net/badgersmc/em/infrastructure/commands/ShopCommands.kt:149 (search query param annotated @Suggests("itemMaterials"))
  src/main/kotlin/net/badgersmc/em/EnthusiaMarket.kt:124-140 (itemMaterialNames built from Material.entries.filter{isItem}; suggestionProviders passed to registerPaperCommands)
  src/main/kotlin/net/badgersmc/em/application/MaterialSuggestions.kt (TC-1 pure filter the provider delegates to)
  nexus-paper v2.1.1 sources: net/badgersmc/nexus/paper/commands/annotations/Suggests.kt (named provider binding); net/badgersmc/nexus/paper/PaperNexusExtensions.kt:32-42 (registerPaperCommands suggestionProviders: Map<String, SuggestionProvider<CommandSourceStack>>); PaperCommandRegistry.kt:84-91 (builder.suggests(provider))
  references used (fully-qualified, no new import lines): com.mojang.brigadier.suggestion.SuggestionProvider ; io.papermc.paper.command.brigadier.CommandSourceStack ; org.bukkit.Material ; net.badgersmc.nexus.paper.commands.annotations.Suggests ; net.badgersmc.em.application.MaterialSuggestions
  verified: ./gradlew compileKotlin → BUILD SUCCESSFUL
  ```
## Perf 2026-06-14 — hopper control hot-path DB I/O (spark: 5.85% server thread)

Root cause: `HopperControlListener.onHopperMove` (fires per hopper transfer tick) calls
`ShopRepository.findByContainer` → synchronous SQLite query on the server thread, up to twice
per event, with no in-memory short-circuit. `idx_shop_container` already exists, so the cost is
call frequency, not query plan (`prepareStatement` alone = 2.16%). Fix: an authoritative
in-memory shop-container index; the hot path never touches the DB. Spark report
https://spark.lucko.me/3RFbDGJIef.

**Sync mechanism — DECIDED 2026-06-14: decorator, not events.** All ~25 `ShopRepository`
consumers (application services, listeners, commands, Bedrock forms, GUI menus) inject the
`ShopRepository` *interface*; DI resolves it via `getBean<ShopRepository>()`. An
`IndexedShopRepository` decorator therefore covers every mutation path transparently with zero
call-site edits, and is the single choke point that cannot be bypassed. Event-driven sync was
rejected: `ShopCreatedEvent` fires only in `SignPlaceListener:216` (NOT in `CreateShopMenu:82`
or `BedrockCreateShopForm:59`), and `ShopDeletedEvent` misses `DeleteShopsMenu:38` /
`ShopEditMenu:131` — those gaps would leave locked shops hopper-exploitable. Container coords are
set only at insert (no relocate path), so create + delete fully cover location changes.

### TDD tasks

- [x] **PERF-1** — `ShopLocationIndex` domain port + in-memory adapter
  References: REQ-282, implementation.md §2 (layer rules), §3.4 (ports), src/main/kotlin/net/badgersmc/em/domain/shop/ShopRepository.kt
  Tag: TDD
  Description: Add domain port `domain/shop/ShopLocationIndex` exposing `shopsAt(world, x, y, z): List<Shop>`
  (empty when none), `put(shop)`, `remove(shop)`, `rebuild(shops: Collection<Shop>)`. Add an in-memory
  adapter (application layer, stdlib only) keyed by a packed (world, x, y, z) coordinate. Failing test
  first: `shopsAt` empty before population; returns indexed shops after `put`/`rebuild`; reflects
  `remove`. Port carries no Bukkit/framework imports (arch denylist).
  Evidence:
  ```
  src/main/kotlin/net/badgersmc/em/domain/shop/ShopRepository.kt (port lives in domain/shop; new ShopLocationIndex port sits beside it)
  src/main/kotlin/net/badgersmc/em/domain/shop/Shop.kt:31-50 (Shop data class — container key fields containerWorld/containerX/containerY/containerZ; hopperAllowIn/hopperAllowOut default true)
  docs/implementation.md §2 (layer rules: domain depends on nothing outside domain + Kotlin stdlib; application depends on domain only) + denylist (org.bukkit/io.papermc/koin/hikari forbidden in domain)
  docs/implementation.md §3.4 (port interfaces live in domain)
  src/test/kotlin/net/badgersmc/em/domain/stall/StallTest.kt:1-24 (test conventions: kotlin.test @Test, assertEquals/assertTrue/assertFalse)
  src/test/kotlin/net/badgersmc/em/application/ContainerTradeServiceTest.kt:51-64 (testShop(...) builder pattern to reuse for fixtures)
  test imports: net.badgersmc.em.domain.shop.Shop ; java.util.UUID ; kotlin.test.Test ; kotlin.test.assertEquals ; kotlin.test.assertTrue
  impl imports: net.badgersmc.em.domain.shop.Shop ; net.badgersmc.em.domain.shop.ShopLocationIndex (port created this task)
  ```

- [x] **PERF-2** — index stays consistent with persisted shop mutations
  References: REQ-282, src/main/kotlin/net/badgersmc/em/infrastructure/persistence/ShopRepositorySql.kt, implementation.md §2
  Tag: TDD
  Description: Implement `IndexedShopRepository` (application layer) decorating any `ShopRepository`
  delegate (decision locked above): delegate every mutation (upsert/insert/update, delete,
  deleteByContainer, deleteByOwner, setGuildOwnership, removeGuildOwnership), update the
  `ShopLocationIndex` after each, and serve `findByContainer` from the index. Upsert replaces the
  prior entry for the same id so changed hopperAllowIn/Out flags are visible (no duplicate);
  `delete(id)` resolves coords via delegate `findById` (write path, not the hot path). `updateStock`
  need not move index keys. (Double-chest half-resolution is PERF-3's listener concern, not the
  repo's.) Failing test first with a mockk delegate: after each mutating op the index matches the
  persisted set; `findByContainer` returns from the index with `verify(exactly = 0)` on the
  delegate's `findByContainer`.
  Evidence:
  ```
  src/main/kotlin/net/badgersmc/em/domain/shop/ShopRepository.kt (interface the decorator implements + delegates to; upsert returns persisted Shop, delete(id), deleteByContainer, deleteByOwner, set/removeGuildOwnership, updateStock)
  src/main/kotlin/net/badgersmc/em/domain/shop/ShopLocationIndex.kt (PERF-1 port: shopsAt/put/remove/rebuild)
  src/main/kotlin/net/badgersmc/em/application/InMemoryShopLocationIndex.kt (PERF-1 adapter used as the real index collaborator in the test)
  src/main/kotlin/net/badgersmc/em/application/ShopManagementService.kt:36-103 (mutation surface: upsert on edit, delete(id), deleteByOwner)
  src/main/kotlin/net/badgersmc/em/infrastructure/persistence/ShopRepositorySql.kt:16-37,92-110 (delegate semantics: upsert→insert returns Shop with generated id; findByContainer query being replaced on hot path)
  src/test/kotlin/net/badgersmc/em/application/ShopManagementServiceTest.kt:1-55 (mockk pattern: mockk(relaxed=true), every{}returns/answers, verify(exactly=0))
  build.gradle.kts:119 (io.mockk:mockk:1.13.11 testImplementation)
  test imports: io.mockk.mockk ; io.mockk.every ; io.mockk.verify ; net.badgersmc.em.domain.shop.Shop ; net.badgersmc.em.domain.shop.ShopRepository ; java.util.UUID ; kotlin.test.Test ; kotlin.test.assertEquals ; kotlin.test.assertTrue ; kotlin.test.assertFalse
  impl imports: net.badgersmc.em.domain.shop.Shop ; net.badgersmc.em.domain.shop.ShopRepository ; net.badgersmc.em.domain.shop.ShopLocationIndex ; java.util.UUID
  ```

- [x] **PERF-3** — hopper control resolves via index, zero DB queries on server thread (MERGED INTO PERF-4 2026-06-15: listener needs no code change — PERF-2's decorator already makes findByContainer index-backed, so no TDD red is possible; the hopper guard test ships as PERF-4's regression proof)
  References: REQ-281, src/main/kotlin/net/badgersmc/em/infrastructure/listeners/HopperControlListener.kt
  Tag: TDD
  Description: With the decorator serving `findByContainer` from memory, `HopperControlListener` likely
  needs no code change — it keeps its `ShopRepository` dependency and receives the decorator via DI.
  Failing test first: inject an `IndexedShopRepository` built over a SQL-delegate spy whose
  `findByContainer`/`queryMany` fail the test if invoked, populate the index, drive the hopper decision,
  and assert correct cancel decisions for hopperAllowIn/hopperAllowOut and pass-through for non-shop
  containers — proving REQ-281's "no DB query on the server thread". If the listener is left untouched,
  this task reduces to the guarding test only.
  Evidence: ``

### INFRA tasks

- [x] **PERF-4** — DI wiring: build, rebuild-on-enable, inject (+ PERF-3 guard test) [code done; runtime DI-boot verification pending — see PERF-VERIFY]
  References: REQ-281, REQ-282, src/main/kotlin/net/badgersmc/em/EnthusiaMarket.kt, implementation.md §3.9
  Tag: INFRA
  Description: Drop `@Repository` from `ShopRepositorySql` (a second bean under the `ShopRepository`
  interface makes nexus DI ambiguous), build `ShopRepositorySql → InMemoryShopLocationIndex →
  IndexedShopRepository` in `onEnable` after the DataSource is registered and before
  registerPaperCommands/registerNexusListeners construct consumers, rebuild the index from
  `shopSqlRepo.all()` (REQ-282), and register the decorator as the sole `ShopRepository` bean (+ the
  index under `ShopLocationIndex`). All ~25 consumers inject the interface, so they transparently get
  the decorator; `HopperControlListener` then resolves from the index (REQ-281). Ships the PERF-3
  guard test. Live verification required (no test boots the DI graph).
  Evidence:
  ```
  src/main/kotlin/net/badgersmc/em/EnthusiaMarket.kt:103-122 (wiring inserted right after ctx.registerBean dataSource, before registerPaperCommands at ~125; fully-qualified refs so no new imports)
  src/main/kotlin/net/badgersmc/em/infrastructure/persistence/ShopRepositorySql.kt:12 (@Repository removed; constructed manually now)
  src/main/kotlin/net/badgersmc/em/application/IndexedShopRepository.kt (PERF-2 decorator wired as the bean)
  src/main/kotlin/net/badgersmc/em/application/InMemoryShopLocationIndex.kt (PERF-1 index, rebuilt on enable)
  src/main/kotlin/net/badgersmc/em/domain/shop/ShopLocationIndex.kt (registered under this type)
  nexus DI mechanics (nexus-core v2.1.1 sources): ComponentRegistry.typeIndex indexes a bean under its type + implemented interfaces; BeanFactory.getBean(type) throws "Multiple beans found of type" when >1 match — so ShopRepositorySql must not stay @Repository while the decorator is registered under ShopRepository. registerBean runs post-create, before first getBean (lazy factories), so the decorator is the only ShopRepository definition.
  src/test/kotlin/architecture/ListenerWiringTest.kt (Konsist static analysis only — does not boot NexusContext, so removing @Repository does not break it)
  src/main/kotlin/net/badgersmc/em/infrastructure/listeners/HopperControlListener.kt (unchanged; receives the decorator via DI)
  guard-test imports: io.mockk.mockk ; io.mockk.every ; io.mockk.verify ; net.badgersmc.em.application.IndexedShopRepository ; net.badgersmc.em.application.InMemoryShopLocationIndex ; net.badgersmc.em.domain.shop.Shop ; net.badgersmc.em.domain.shop.ShopRepository ; org.bukkit.Location ; org.bukkit.block.Block ; org.bukkit.block.Container ; org.bukkit.event.inventory.InventoryMoveItemEvent ; org.bukkit.inventory.Inventory ; org.bukkit.inventory.ItemStack ; java.util.UUID ; kotlin.test.Test ; kotlin.test.assertTrue
  ```

### DOC tasks

- [x] **PERF-5** — document the index component + data flow
  References: REQ-281, REQ-282, implementation.md §3, docs/db-schema.md
  Tag: DOC
  Description: Add a component-design entry for `ShopLocationIndex` (layer, port, adapter, evidence
  sources) and a data-flow subsection for the hopper hot path in `implementation.md`. (db-schema.md does
  not document indexes, so no edit there — idx_shop_container now backs admin/maintenance reads, not the
  hopper hot path; recorded here instead.)
  Evidence:
  ```
  docs/implementation.md §3.9 (decorator wiring note), §3.10 (ShopLocationIndex + IndexedShopRepository component), §4.6 (hopper hot-path data flow) — added this task
  src/main/kotlin/net/badgersmc/em/domain/shop/ShopLocationIndex.kt ; src/main/kotlin/net/badgersmc/em/application/IndexedShopRepository.kt (cited as evidence sources in §3.10)
  docs/db-schema.md (inspected: no index documentation section, so nothing to amend)
  ```

- [x] **PERF-VERIFY** — live runtime verification of the hopper fix
  References: REQ-281, REQ-282
  Tag: INFRA
  Description: No unit test boots NexusContext, so PERF-4's DI wiring is unproven at runtime. On a server
  (test server, or the live server during a low-population window — NOT a hot-swap on 33 live players):
  build the shadowJar, deploy, confirm clean enable (no "Multiple beans"/"No bean" for ShopRepository,
  "EnthusiaMarket enabled" logged), exercise a locked-hopper shop, then re-run a spark profiler and
  confirm HopperControlListener.onHopperMove / ShopRepositorySql.findByContainer is gone from the
  server-thread hot path (was 5.85%, baseline https://spark.lucko.me/3RFbDGJIef).
  DI-BOOT VERIFIED 2026-06-15 on test server C:\Users\Noah\Desktop\test_net\lobby\SanityCheck (Leaf
  1.21.11, full deps): "EnthusiaMarket enabled (v0.2.0)", 0 ShopRepository DI errors, HopperControlListener
  registered (index-backed repo), 14 @Listener beans, server reached Done. (Had to swap the test box's
  stale LumaGuilds-2.1.0.jar — missing net.lumalyte.lg.api.GuildLookup — for the freshly-built one;
  stale copy saved as plugins/LumaGuilds-2.1.0.jar.stale-bak.)
  SPARK PROOF DONE 2026-06-15: fix deployed to live (remote 170.205.24.14), 25 players, TPS 20.00 (was 18.34
  @33 players pre-fix). Profile https://spark.lucko.me/ZNDUJN57Yg (3.2MB, populated): net/badgersmc =
  net.badgersmc = badgersmc/em = onHopperMove = HopperControlListener = findByContainer = ShopRepositorySql =
  IndexedShopRepository = 0 hits, while vanilla HopperBlockEntity=51 + InventoryMoveItem=10 confirm hoppers
  were active and lumalyte=57 confirms plugin frames CAN appear. EM hopper SQL hotspot (was 5.85% top of
  Server thread, baseline https://spark.lucko.me/3RFbDGJIef) is eliminated. Gotcha: `--thread "Server thread"`
  yielded an empty "No Data" profile on this Leaf server; run `/spark profiler start --timeout N` WITHOUT a
  thread filter (matches how the baseline was captured). Pre-existing unrelated finding: BlockProtectionListener,
  ExplodeCleanupListener, ShopCreateListener, ShopInteractListener fail to register — inject
  java.util.logging.Logger with no Logger bean (not caused by PERF; flagged as separate task).
  Evidence: spark report ZNDUJN57Yg vs baseline 3RFbDGJIef; live TPS via papermcp server_info.

---

## Unified Shop Creation & Menu UX (REQ-289..295)

### TDD-289 — Unified creation GUI with direction picker

- [x] TDD: RED — Write failing test: CreateShopMenu opens with direction selector (SELL/BUY/TRADE buttons)
- [x] TDD: GREEN — Add direction picker to CreateShopMenu. Replace hardcoded `SignDirection.SELL` in ShopCreateListener
  with GUI-chosen direction. Update BedrockCreateShopForm to include direction toggle.
- [x] Add cost-type picker: Vault currency (default) vs barter item. For barter, capture item from player hand
  (mirrors TRADE line-3 parsing in SignPlaceListener) and set costItem + costAmount.
- [x] Update `ShopFactory.build` call site in both GUIs to pass the chosen direction + cost values.
- **Ref:** REQ-289, REQ-012
- **Evidence:** ShopFactory.kt:30-31 — `costItemBase64: String? = null, costAmountOverride: Int? = null`; CreateShopMenu.kt:31-65 — direction selector row, cost picker, confirm passes direction+params; CreateShopMenuDirectionTest.kt — GREEN test asserts costItemBase64 + costAmountOverride round-trip

### TDD-290 — Sign text opens GUI instead of creating directly

- [x] TDD: RED — Write failing test: SignPlaceListener.onSignPlace with [BUY] opens CreateShopMenu pre-populated
  with direction=BUY instead of creating shop directly
- [x] TDD: GREEN — Change SignPlaceListener to open CreateShopMenu (or BedrockCreateShopForm) with parsed
  direction, amount, cost pre-filled. Remove direct Shop construction from SignPlaceListener.
- [x] Update ShopSignRenderer to use `"Buy"`/`"Sell"`/`"Trade"` instead of raw `direction.name`.
- **Ref:** REQ-290, REQ-005 (superseded)
- **Evidence:** SignPlaceListener.kt:170-207 — opens CreateShopMenu instead of constructing Shop; SignPlaceListenerTest.kt — verifies event cancelled, upsert never called; ShopSignRenderer.kt — human-readable direction names

### TDD-291 — PurchaseMenu context (owner, stock, direction)

- [x] TDD: RED — Write failing test: PurchaseMenu renders owner name, stock count, and direction label
- [x] TDD: GREEN — Add owner name (from Bukkit.getOfflinePlayer), trades-available (from shop.stockCount /
  sellAmount), and direction label to PurchaseMenu + BedrockPurchaseForm
- **Ref:** REQ-291
- **Evidence:** PurchaseMenu.kt:50-68 — added ownerName from Bukkit.getOfflinePlayer, tradesAvailable from stockCount/sellAmount, dirLabel from direction; en_US.yml:276-278 — gui.shop.sell_lore_direction/owner/stock keys

### TDD-292 — OwnedShopsMenu status in lore

- [x] TDD: RED — Write failing test: OwnedShopsMenu icon lore includes direction, stock, frozen
- [x] TDD: GREEN — Add direction string, trades-available, and frozen state to OwnedShopsMenu icon lore
- **Ref:** REQ-292
- **Evidence:** OwnedShopsMenu.kt:32-43 — dirLabel, tradesAvailable, frozenLabel added to lore; en_US.yml:316-318 — gui.shop.owned.dir_lore/stock_lore/frozen_lore

### TDD-293 — ShopEditMenu shows stock + direction

- [x] TDD: RED — Write failing test: ShopEditMenu displays stock count and direction
- [x] TDD: GREEN — Add stock count (shop.stockCount / sellAmount) and direction label to ShopEditMenu
- **Ref:** REQ-293
- **Evidence:** ShopEditMenu.kt:58-71 — OAK_SIGN info item at (0,1) with direction label + stock count lore; en_US.yml:321-322 — gui.shop.edit.direction/stock keys

### TDD-294 — SearchResultsMenu direction in lore

- [x] TDD: RED — Write failing test: search result lore includes direction (BUY/SELL/TRADE)
- [x] TDD: GREEN — Add direction to SearchResultsMenu result lore line
- **Ref:** REQ-294
- **Evidence:** SearchResultsMenu.kt:46-52 — dirLabel with MiniMessage color tags added to lang.msg; en_US.yml:291 — gui.shop.search.result now includes <dir> placeholder

### INFRA-295 — Normalize GUI text (remove bold, standardize colors)

- [x] Remove all `<bold>` tags from `en_US.yml` GUI entries.
- [x] Standardize color scheme per REQ-295: green=action, red=delete, gold=currency, white=info, gray=secondary,
  aqua=nav, yellow=warning, light_purple=barter/TRADE.
- [x] Verify no `<em>`, `<i>`, `<bold>`, `<b>` tags remain in GUI keys.
- **REF:** REQ-295
- **Evidence:** en_US.yml — 11 `<bold>` tags removed; zero `<em>/<i>/<b>/<bold>` tags remaining; colors already aligned per existing convention

---

## Wiki — GitHub Pages player docs (REQ-296..298)

### DOC-296 — Wiki scaffold: mkdocs config, directory structure, and all content pages

- [x] **DOC-296** — Build the complete mkdocs-material wiki mirroring LumaGuilds layout
  References: REQ-296, REQ-297
  Tag: DOC
  Description: Create `mkdocs.yml` (site name "EnthusiaMarket", URL `badgersmc.github.io/EnthusiaMarket`, indigo theme, awesome-pages, redirects, llmstxt plugins). Create `wiki/requirements.txt` (mkdocs 1.6.1, material 9.5.49, awesome-pages 2.9.3, redirects 1.2.2, llmstxt 0.2.0). Create `wiki/docs/.pages` defining Getting Started → Players → Admins → Developers nav order. Create `wiki/docs/index.md` (home page with nav cards). Create `wiki/docs/getting-started/` (welcome, walkthrough, faq). Create `wiki/docs/players/` (how-do-i, stalls, rent, shop-creation, buy-sell-trade, barter-vault, shop-search, shop-management, bedrock). Create `wiki/docs/admins/` (installation, config, permissions, integration, geyser, troubleshooting). Create `wiki/docs/developers/` (architecture, domain, application, infrastructure). All pages must carry YAML frontmatter matching LumaGuilds schema (title, audience, topic, summary, keywords, related, updated). Cross-reference links must be relative and valid. Verify with `mkdocs build --strict` → 0 warnings.
  Evidence: `mkdocs build --strict` passes 0 warnings; lint_frontmatter.py 28/28 pages OK; check_topic_parity.py 14/14 player pages OK; 33 files committed (28 wiki pages + 5 config/tool files); PR #74`

### INFRA-296 — Wiki CI workflows, lint tools, and markdown lint config

- [x] **INFRA-296** — Add wiki quality gates and auto-deployment
  References: REQ-297, REQ-298
  Tag: INFRA
  Description: Create `.github/workflows/wiki-deploy.yml` (build + deploy to GitHub Pages on push to main touching wiki/**, mkdocs.yml). Create `.github/workflows/wiki-checks.yml` (frontmatter lint, topic parity, markdown lint, mkdocs strict build on PR). Create `tools/wiki/lint_frontmatter.py` (pyyaml-based frontmatter validator). Create `tools/wiki/check_topic_parity.py` (ensure every wiki page topic has a corresponding in-game help topic). Create `.markdownlint.jsonc` (MD013/025/033/034/041/047/060 off, MD031/040 on, MD024 siblings_only). Verify wiki-deploy.yml targets `badgersmc.github.io/EnthusiaMarket`.
  Evidence: `mkdocs.yml site_url: badgersmc.github.io/EnthusiaMarket; wiki-deploy.yml pushes on main; wiki-checks.yml 4 jobs (frontmatter-lint, topic-parity, markdown-lint, mkdocs-strict-build); lint_frontmatter.py adapted from LumaGuilds (SLUG_EXEMPT reduced to index.md only); check_topic_parity.py adapted for EM (frontmatter check only, no HelpTopics yet); .markdownlint.jsonc copied from LumaGuilds`

---

## Maintenance freeze + shop-freeze audit follow-ups (REQ-302..304)

Audit of PR #186 (2026-08-01) produced three in-scope findings converted to requirements. TDD-302 closes the shop-freeze invariant gap; TDD-303 hardens freeze activation; DOC-304 codifies the freeze-window transaction contract.

- [x] **TDD-302** — ShopFreezeStateListener unfreezes on ANY non-OWNED → OWNED/UNOWNED transition
  References: REQ-302
  Tag: TDD
  Description: Replace the source-state whitelist in `ShopFreezeStateListener.shouldUnfreeze` with a source-agnostic predicate: unfreeze when `current ∈ {OWNED, UNOWNED}` AND `previous != OWNED`. This closes the L-1 gap where AUCTIONING/RE_AUCTIONING → OWNED/UNOWNED left shops frozen. Keep OWNED → OWNED excluded (manual /shop edit freeze must survive a rent-extension re-fire). Update `ShopFreezeStateListenerTest` — existing cases must stay green; add cases for AUCTIONING → OWNED, RE_AUCTIONING → OWNED, AUCTIONING → UNOWNED, RE_AUCTIONING → UNOWNED (all unfreeze).
  Evidence: `src/main/kotlin/net/badgersmc/em/infrastructure/listeners/ShopFreezeStateListener.kt:60-65`, `src/test/kotlin/net/badgersmc/em/infrastructure/listeners/ShopFreezeStateListenerTest.kt` — 13/13 green after predicate change to `previous != OWNED`; 4 new AUCTIONING/RE_AUCTIONING cases red before, green after.

- [x] **TDD-303** — MaintenanceFreezeRepositorySql.begin() self-heals a missing row
  References: REQ-303
  Tag: TDD
  Description: In `MaintenanceFreezeRepositorySql.begin()`, check the UPDATE affected-row count; when zero rows matched (V026 seed row deleted), fall back to an INSERT of the (1, frozen=1, started_at) row. Portable across SQLite + MariaDB — no `INSERT OR REPLACE` (SQLite-only), no `ON DUPLICATE KEY` (MariaDB-only). Add a repo test: delete the row, call begin(), assert frozenSince() returns the start instant and the row is recreated.
  Evidence: `src/main/kotlin/net/badgersmc/em/infrastructure/persistence/MaintenanceFreezeRepositorySql.kt:35-44`, `src/test/kotlin/net/badgersmc/em/infrastructure/persistence/MaintenanceFreezeRepositorySqlTest.kt` — 8/8 green after UPDATE→INSERT fallback; `begin recreates the state row when it was deleted` red before, green after.

- [x] **DOC-304** — Document the freeze-window transaction contract
  References: REQ-304
  Tag: DOC
  Description: Add a wiki admin page (or extend the existing maintenance-freeze documentation) stating that rent payments and stall buyouts remain live during a maintenance freeze and their timers receive both the interval credit and the unfreeze shift. Reference REQ-304 as the contract source.
  Evidence: `wiki/docs/admins/maintenance.md` (created 2026-08-01, frontmatter-validated against lint_frontmatter schema), `docs/requirements.md` REQ-304

---

## Potion-effect stacking exploit in market stalls (REQ-305)

Critical exploit: MC 1.21 applies splash/cloud potion effects additively, so repeated splashes (or a lingering cloud re-applying each tick) inside a stall stack durations without bound (observed: Resistance IV with ~52-day duration). WG `POTION_SPLASH: DENY` exists in the provisioner but only covers provisioned regions and only the thrown-splash event. Runtime listener enforces the invariant for every stall region.

- [x] **TDD-305** — PotionSplashPreventionListener blocks potion effects inside market regions
  References: REQ-305
  Tag: TDD
  Description: Create `src/main/kotlin/net/badgersmc/em/infrastructure/listeners/PotionSplashPreventionListener.kt` (@Listener + @Component, deps: RegionProvider + EnthusiaMarketConfig) with four handlers, each cancelling when the target entity/cloud is inside a market region (`regions.regionAt(world, x, y, z)?.startsWith(config.market.regionPrefix)`):
  - `PotionSplashEvent` — cancel when the potion entity's location is in a market region.
  - `LingeringPotionSplashEvent` — cancel when the potion entity's location is in a market region (prevents area-effect-cloud creation).
  - `AreaEffectCloudApplyEvent` — cancel when the cloud is in a market region (covers clouds drifting in from outside).
  - `EntityPotionEffectEvent` — cancel when cause ∈ {POTION_SPLASH, AREA_EFFECT_CLOUD, ARROW} and the affected entity is in a market region (covers tipped arrows + any splash landing on an entity in the region).
  Test `PotionSplashPreventionListenerTest` with mocked RegionProvider: splash in region cancelled; splash outside region allowed; lingering in region cancelled; cloud apply in region cancelled; arrow effect on entity in region cancelled; same-state/non-potion causes (BEACON, POTION_DRINK, MILK) NOT cancelled.
  Evidence: `src/main/kotlin/net/badgersmc/em/infrastructure/worldguard/WorldGuardRegionProvisioner.kt:81-82` (existing flag, insufficient), `src/main/kotlin/net/badgersmc/em/infrastructure/listeners/EntityLimitListener.kt:104-105` (regionAt + prefix pattern), `src/test/kotlin/net/badgersmc/em/infrastructure/listeners/GuildShopPolicyEntryListenerTest.kt` (mock RegionProvider pattern) — 14/14 green, detekt clean, ListenerWiringTest 3/3 green.

- [x] **DOC-305** — Document potion-splash prevention in the wiki
  References: REQ-305
  Tag: DOC
  Description: Add a short section to `wiki/docs/admins/` (e.g. in `maintenance.md` or a new `market-protection.md`) stating potion effects (splash/lingering/cloud/tipped arrow) are cancelled for entities inside stall regions; note the WG flag is provision-time-only and the runtime listener enforces the invariant for all regions.
  Evidence: `wiki/docs/admins/market-protection.md` (created 2026-08-02, frontmatter-validated), `docs/requirements.md` REQ-305

---

## 26.2 ownership-integrity hardening (REQ-314..322)

Baseline: current `main` at `8d04bd9` (PR #194 Staff Market integration). This milestone must preserve REQ-306..313 moderation behavior before changing ordinary ownership lifecycles.

- [x] **INFRA-320** -- Characterize and lock PR #194 moderation baseline
  References: REQ-320, REQ-306, REQ-307, REQ-308, REQ-309, REQ-310, REQ-311, implementation.md 3.11
  Tag: INFRA
  Description: Verify the existing PR #194 moderation characterization suite is green on the exact 8d04bd9 baseline before ownership refactoring. Record the dependency bootstrap required by current CI; this checkpoint changes no production behavior.
  Evidence: `src/test/kotlin/net/badgersmc/em/application/AuctionModerationIntegrationTest.kt; src/test/kotlin/net/badgersmc/em/infrastructure/moderation/JdbcMarketModerationStoreTest.kt; docs/moderation-provider.md; .github/workflows/build.yml; 2026-09-29: ./gradlew test -PuseMavenLocal=true --tests AuctionModerationIntegrationTest --tests JdbcMarketModerationStoreTest -> BUILD SUCCESSFUL`

- [x] **TDD-324** -- Eviction rejects moderation-reserved stalls before mutation
  References: REQ-320, REQ-306, REQ-307, REQ-311, implementation.md 3.11
  Tag: TDD
  Description: Add a failing StallEvictionService test proving a moderation-reserved stall is rejected before StallRepository.save, shop deletion, WorldGuard cleanup, or IP-release side effects. Implement the minimum MarketMutationGate check and a controlled Blocked result; preserve the existing durable repository fence as defense in depth.
  Evidence: `src/main/kotlin/net/badgersmc/em/application/StallEvictionService.kt; src/main/kotlin/net/badgersmc/em/domain/ports/MarketMutationGate.kt; src/main/kotlin/net/badgersmc/em/infrastructure/commands/AdminCommands.kt; src/test/kotlin/net/badgersmc/em/application/StallEvictionServiceTest.kt; src/test/kotlin/net/badgersmc/em/application/AuctionModerationIntegrationTest.kt; src/test/kotlin/net/badgersmc/em/infrastructure/moderation/JdbcMarketModerationStoreTest.kt; docs/moderation-provider.md; 2026-09-29 focused red -> green; full suite 757 tests, 0 failures/errors, 7 skipped; local JdbcMarketModerationMariaDbTest 6/6 skipped, CI non-skip gate still authoritative`

- [x] **TDD-314** — Count only actively held SOLO stalls
  References: REQ-314, implementation.md §3.11
  Tag: TDD
  Description: Write a failing StallOwnershipCounter test with the same SOLO owner across OWNED, GRACE, AUCTIONING, RE_AUCTIONING, EMERGENCY_AUCTIONING, UNOWNED, and MODERATION_HOLD rows; assert only OWNED and GRACE contribute to total and per-kind limits, then implement the minimum state filter.
  Evidence: `src/main/kotlin/net/badgersmc/em/application/StallOwnershipCounter.kt:14-18; src/main/kotlin/net/badgersmc/em/domain/stall/Stall.kt:89-92; src/main/kotlin/net/badgersmc/em/domain/stall/StallState.kt; src/test/kotlin/net/badgersmc/em/application/StallOwnershipCounterTest.kt; docs/requirements.md REQ-314`

- [x] **TDD-315** -- Clear delegated members on ownership replacement
  References: REQ-315, implementation.md 3.11
  Tag: TDD
  Description: Write a failing Stall domain test proving awardTo starts the successor ownership context with an empty delegated-member roster, then implement only that invariant. Canonical release-to-UNOWNED behavior is deferred to TDD-318.
  Evidence: `src/main/kotlin/net/badgersmc/em/domain/stall/Stall.kt:89-104; src/test/kotlin/net/badgersmc/em/domain/stall/StallTest.kt; docs/requirements.md REQ-315`

- [x] **TDD-316** — Direct sell-offer transfer cleans previous-owner state
  References: REQ-316, REQ-317, REQ-320, implementation.md §3.11
  Tag: TDD
  Description: Prove SellOfferService.purchase currently transfers the Stall row without removing non-admin shops from the previous ownership context or resynchronizing region access. On a successful sale, delete every bound shop with adminShop=false, preserve admin shops, and replace WorldGuard ownership through RegionMemberSync.setOwner while retaining PR #194 acquisition-permit and mutation-gate fencing. Cleanup runs only after the ownership save; cleanup or WG-sync failures must not refund or roll back an already-committed transfer and must emit a compensation alert for operator repair.
  Evidence: `src/main/kotlin/net/badgersmc/em/application/SellOfferService.kt:90-165; src/main/kotlin/net/badgersmc/em/domain/shop/Shop.kt; src/main/kotlin/net/badgersmc/em/domain/shop/ShopRepository.kt; net.badgersmc.em.domain.shop.ShopRepository; src/main/kotlin/net/badgersmc/em/domain/ports/RegionMemberSync.kt; net.badgersmc.em.domain.ports.RegionMemberSync; src/main/kotlin/net/badgersmc/em/infrastructure/worldguard/WorldGuardRegionMemberSync.kt:35-45; src/main/kotlin/net/badgersmc/em/infrastructure/listeners/BlockProtectionListener.kt:35-104; src/test/kotlin/net/badgersmc/em/application/SellOfferServiceTest.kt; 2026-09-29 focused red -> green; full suite 759 tests, 0 failures/errors, 7 skipped; local JdbcMarketModerationMariaDbTest 6/6 skipped, CI non-skip gate remains authoritative`

- [x] **TDD-317** — Auction award cleans previous-owner state
  References: REQ-316, REQ-317, REQ-320, implementation.md §3.11
  Tag: TDD
  Description: Prove a successful normal or emergency auction award removes every non-admin shop bound to the previous ownership context while preserving admin shops. Run cleanup only after the stall award save has succeeded; cleanup failure must not reopen the auction, refund the winner, or undo the committed ownership award. Preserve the existing RegionMemberSync.setOwner path, close-first/charge-exactly-once/refund ordering, ownership-limit checks, MarketMutationGate skips, and winner acquisition permit.
  Evidence: `src/main/kotlin/net/badgersmc/em/application/AuctionLifecycleService.kt:549-823; src/main/kotlin/net/badgersmc/em/domain/shop/Shop.kt; src/main/kotlin/net/badgersmc/em/domain/shop/ShopRepository.kt; net.badgersmc.em.domain.shop.ShopRepository; src/main/kotlin/net/badgersmc/em/domain/ports/RegionMemberSync.kt; src/main/kotlin/net/badgersmc/em/infrastructure/worldguard/WorldGuardRegionMemberSync.kt:35-45; src/test/kotlin/net/badgersmc/em/application/AuctionLifecycleServiceTest.kt; src/test/kotlin/net/badgersmc/em/application/AuctionLifecycleSchematicTest.kt; src/test/kotlin/net/badgersmc/em/application/AuctionModerationIntegrationTest.kt; 2026-09-29 focused red -> green; full suite 762 tests, 0 failures/errors, 7 skipped`

- [x] **TDD-318** — Auction-driven release uses canonical UNOWNED cleanup
  References: REQ-318, REQ-320, implementation.md §3.11
  Tag: TDD
  Description: Add a failing emergency-auction no-bid test proving every auction-driven release path clears owner, ownerSince, winningBid, delegated members, and nextRentAt, removes prior non-admin shops while preserving admin shops, clears WorldGuard access, and releases the previous owner's stall IP reservation. Route no-bid settlement, closeWithoutAward, system-auction cancellation/revert, and failed-award recovery through one canonical auction release helper while preserving moderation gates, auction close/refund ordering, and best-effort cleanup semantics.
  Evidence: `src/main/kotlin/net/badgersmc/em/application/AuctionLifecycleService.kt:420-914; src/main/kotlin/net/badgersmc/em/application/StallEvictionService.kt:43-88; src/main/kotlin/net/badgersmc/em/domain/stall/Stall.kt:89-117; src/main/kotlin/net/badgersmc/em/domain/shop/ShopRepository.kt; src/main/kotlin/net/badgersmc/em/domain/ports/RegionMemberSync.kt; src/main/kotlin/net/badgersmc/em/application/IpLimiter.kt:63-103; src/test/kotlin/net/badgersmc/em/application/AuctionLifecycleServiceTest.kt; docs/requirements.md REQ-318, REQ-320; 2026-09-29 focused red -> green; Konsist LayerRulesTest green; full suite 763 tests, 0 failures/errors, 7 skipped`

- [x] **TDD-326** — Rent orphan recovery clears canonical stall and shop state
  References: REQ-318, REQ-319, REQ-320, implementation.md §3.11
  Tag: TDD
  Description: Add a failing RentCollectionService test proving an orphaned EMERGENCY_AUCTIONING stall with no open auction is released through Stall.releaseOwnership(), removing stale owner/ownerSince/winningBid/members/nextRentAt data and deleting bound non-admin shops while preserving admin shops. A second tick must be idempotent. Keep this cycle limited to collaborators already present on RentCollectionService.
  Evidence: `src/main/kotlin/net/badgersmc/em/application/RentCollectionService.kt:35-41,59-90,208-246; src/main/kotlin/net/badgersmc/em/domain/stall/Stall.kt:94-117; src/main/kotlin/net/badgersmc/em/domain/shop/Shop.kt; src/main/kotlin/net/badgersmc/em/domain/shop/ShopRepository.kt; src/test/kotlin/net/badgersmc/em/application/RentCollectionServiceTest.kt; docs/requirements.md REQ-318, REQ-319, REQ-320; 2026-09-29 focused red -> green; net.badgersmc.em.architecture.LayerRulesTest green; full suite 764 tests, 0 failures/errors, 7 skipped`

- [x] **TDD-325** — Rent orphan recovery clears access/IP and honors moderation lock
  References: REQ-318, REQ-320, implementation.md §3.11
  Tag: TDD
  Description: Extend orphan recovery with the missing lifecycle collaborators after TDD-326: skip a moderation-locked emergency stall without mutation; persist the canonical UNOWNED row before destructive projection cleanup so the durable repository fence can reject a race safely; then clear WorldGuard owners/members and release the previous owner's stall IP reservation. Prove the behavior without changing auction or moderation-provider semantics.
  Evidence: `src/main/kotlin/net/badgersmc/em/application/RentCollectionService.kt; src/main/kotlin/net/badgersmc/em/domain/ports/MarketMutationGate.kt; src/main/kotlin/net/badgersmc/em/domain/ports/RegionMemberSync.kt; src/main/kotlin/net/badgersmc/em/application/IpLimiter.kt; src/main/kotlin/net/badgersmc/em/infrastructure/moderation/DurableMarketMutationGate.kt; src/test/kotlin/net/badgersmc/em/application/RentCollectionServiceTest.kt; src/test/kotlin/net/badgersmc/em/application/SchematicRestoreTest.kt; docs/requirements.md REQ-318, REQ-320; 2026-09-29 focused red -> green; net.badgersmc.em.architecture.LayerRulesTest green; full suite 765 tests, 0 failures/errors, 7 skipped`

- [x] **TDD-319** — Emergency auction begins from a clean forfeited stall
  References: REQ-319, REQ-280, REQ-271, REQ-320, implementation.md §3.11
  Tag: TDD
  Description: Add a failing GRACE → EMERGENCY_AUCTIONING test proving forfeiture persists the emergency state with the former owner retained only as seller provenance and delegated members cleared, creates the emergency auction, then releases the former owner's stall IP reservation, removes non-admin shops while preserving admin shops, clears WorldGuard owners/members, and attempts schematic restore when enabled. Cleanup must occur only after both the authoritative stall save and auction insert succeed so PR #194 repository fencing and auction-write failures cannot cause destructive side effects.
  Evidence: `src/main/kotlin/net/badgersmc/em/application/RentCollectionService.kt:115-255; src/main/kotlin/net/badgersmc/em/domain/ports/SchematicService.kt; src/main/kotlin/net/badgersmc/em/domain/ports/RegionMemberSync.kt; src/main/kotlin/net/badgersmc/em/application/IpLimiter.kt; src/main/kotlin/net/badgersmc/em/infrastructure/moderation/DurableMarketMutationGate.kt; src/test/kotlin/net/badgersmc/em/application/RentCollectionServiceTest.kt; src/test/kotlin/net/badgersmc/em/application/SchematicRestoreTest.kt; docs/requirements.md REQ-319, REQ-320; 2026-09-29 focused red -> green; architecture gate green; full suite 766 tests, 0 failures/errors, 7 skipped`

- [x] **TDD-327** — Active rent enforcement honors moderation locks
  References: REQ-320, REQ-306, REQ-307, REQ-311, implementation.md §3.11
  Tag: TDD
  Description: Prove RentCollectionService skips moderation-locked OWNED and GRACE stalls before shop freeze, state mutation, or emergency-auction creation. Preserve the durable repository fence as defense in depth and do not alter Staff Market snapshot/restore semantics.
  Evidence: `src/main/kotlin/net/badgersmc/em/application/RentCollectionService.kt; src/main/kotlin/net/badgersmc/em/domain/ports/MarketMutationGate.kt; src/main/kotlin/net/badgersmc/em/infrastructure/moderation/DurableMarketMutationGate.kt; src/test/kotlin/net/badgersmc/em/application/RentCollectionServiceTest.kt; docs/requirements.md REQ-320; 2026-09-29 focused red -> green; net.badgersmc.em.architecture.LayerRulesTest green; full suite 767 tests, 0 failures/errors, 7 skipped`

- [x] **TDD-321** — Conservative legacy ownership reconciliation
  References: REQ-321, REQ-316, REQ-318, REQ-320, docs/db-schema.md
  Tag: TDD
  Description: Add V029 as a conservative, idempotent database reconciliation. Delete non-admin shops only when stale ownership is provable: a SOLO OWNED/GRACE stall whose shop owner matches neither the current owner nor a current delegated member, a true UNOWNED or EMERGENCY_AUCTIONING stall, or a system AUCTIONING/RE_AUCTIONING stall with owner_type=NONE. Normalize UNOWNED ownership fields and clear delegated members from vacant/system/emergency auction states. Preserve admin shops and all guild-owned active data, skip MODERATION_HOLD and any stall with a durable market_moderation_locks reservation, and leave WorldGuard to the existing DB-authoritative /em rg resync projection repair.
  Evidence: `src/main/resources/migrations/V001__init.sql; src/main/resources/migrations/V004__shops.sql; src/main/resources/migrations/V008__stall_members.sql; src/main/resources/migrations/V011__stall_next_rent.sql; src/main/resources/migrations/V021__drop_shop_guild.sql; src/main/resources/migrations/V028__market_moderation_provider.sql; src/test/kotlin/net/badgersmc/em/infrastructure/persistence/UnfreezeOwnedStallsMigrationTest.kt; net.badgersmc.nexus.persistence.DatabaseFactory; net.badgersmc.nexus.persistence.DatabaseSpec; net.badgersmc.nexus.persistence.MigrationRunner; javax.sql.DataSource; src/main/kotlin/net/badgersmc/em/infrastructure/commands/AdminCommands.kt:580-633; docs/moderation-provider.md; docs/requirements.md REQ-321; 2026-09-29 copied-live-db validation after delegated-member fix: 62 provably stale non-admin shops removed, 41 legitimate delegated-member shops preserved, 69 active guild shops preserved, 3 stale member rosters cleared, 2 stale UNOWNED rows normalized, integrity_check=ok, second run content-idempotent; focused red -> green; LegacyOwnershipReconciliationMigrationTest 2/2 green; net.badgersmc.em.architecture.LayerRulesTest green; full suite 769 tests, 0 failures/errors, 7 skipped`

- [x] **TDD-322** — Bulk rent extension service
  References: REQ-322, implementation.md §3.12
  Tag: TDD
  Description: Add a BulkRentExtensionService that applies a positive administrative deadline credit without charging players or guild banks. Process only unlocked OWNED/GRACE stalls, add the requested duration to the existing nextRentAt or the legacy ownerSince + collection interval due-date estimate when no deadline exists (falling back to supplied now only when no owner timestamp exists), isolate per-stall gate/save failures, skip all other lifecycle states and moderation locks, and return updated/recovered/skipped/failed counts. A GRACE stall returns to OWNED only when the shifted deadline is strictly after now and must emit the normal state-change event so penalty shops unfreeze through ShopFreezeStateListener.
  Evidence: `src/main/kotlin/net/badgersmc/em/application/StallRentExtensionService.kt; src/main/kotlin/net/badgersmc/em/domain/ports/MarketMutationGate.kt; src/main/kotlin/net/badgersmc/em/infrastructure/listeners/ShopFreezeStateListener.kt; src/main/kotlin/net/badgersmc/em/events/StallStateChangedEvent.kt; src/main/kotlin/net/badgersmc/em/domain/stall/Stall.kt; src/main/kotlin/net/badgersmc/em/domain/stall/StallRepository.kt; src/test/kotlin/net/badgersmc/em/application/StallRentExtensionServiceTest.kt; net.badgersmc.nexus.annotations.Service; org.bukkit.Bukkit; java.time.Duration; java.time.Instant; java.util.logging.Logger; docs/requirements.md REQ-322; docs/implementation.md §3.12; 2026-09-29 focused red -> green; BulkRentExtensionServiceTest 2/2 green; net.badgersmc.em.architecture.LayerRulesTest green; full suite 771 tests, 0 failures/errors, 7 skipped`

- [x] **TDD-323** — Wire /em rent extendall <duration>
  References: REQ-322, implementation.md §3.12
  Tag: TDD
  Description: Wire /em rent extendall <duration> to BulkRentExtensionService under a dedicated enthusiamarket.admin.rent permission. Accept strict positive whole-number durations with m, h, or d suffixes (for example 30m, 12h, 7d), reject zero/negative/malformed values before invoking the service, and return localized updated/recovered/skipped/failed counts. Add the permission beneath enthusiamarket.admin and keep the command free of economy mutations because the application service is a deadline credit only.
  Evidence: `src/main/kotlin/net/badgersmc/em/infrastructure/commands/AdminCommands.kt; src/test/kotlin/net/badgersmc/em/infrastructure/commands/AdminCommandsTest.kt; src/main/resources/lang/en_US.yml; src/main/resources/paper-plugin.yml; src/main/kotlin/net/badgersmc/em/application/BulkRentExtensionService.kt; net.badgersmc.nexus.paper.commands.annotations.Permission; net.badgersmc.nexus.paper.commands.annotations.Subcommand; net.badgersmc.nexus.commands.annotations.Arg; java.time.Duration; java.time.Instant; docs/requirements.md REQ-322; docs/implementation.md §3.12; 2026-09-29 focused red -> green; net.badgersmc.em.architecture.LayerRulesTest green; full suite 772 tests, 0 failures/errors, 7 skipped`

- [x] **DOC-322** — Document ownership invariants and bulk rent extension
  References: REQ-314, REQ-315, REQ-316, REQ-317, REQ-318, REQ-319, REQ-320, REQ-321, REQ-322
  Tag: DOC
  Description: Update operator/developer docs after implementation with the authoritative active-owner states, transfer cleanup rules, moderation boundary, reconciliation behavior, and /em rent extendall usage.
  Evidence: `docs/ownership-integrity-26.2.md; docs/implementation.md §3.11-3.12; docs/db-schema.md V029; src/main/resources/migrations/V029__ownership_integrity_reconciliation.sql; src/main/kotlin/net/badgersmc/em/infrastructure/commands/AdminCommands.kt; src/main/resources/paper-plugin.yml; src/main/resources/lang/en_US.yml`

## Local Discord bug-fix review (2026-10-03)

- [x] **TDD-327** — REQ-323/324: enforce current guild permissions and roster projection; GuildShopAccessTest and GuildStallProtectionTest.
- [x] **TDD-328** — REQ-325/326: guild-bank API, sellback, durable guild auction escrow/awards; GuildSellbackTest, GuildAuctionTest, AuctionRepositorySqlTest and LumaGuilds GuildLookupImplTest.
- [x] **TDD-329** — REQ-327/328: Java/Bedrock authority checks, sign redraws and spear creation; ContainerStockListenerTest, ShopCreateListenerTest and editor tests.
- [x] **TDD-330** — REQ-329/330: creature matching, visitor boundaries and double-chest hopper guard; SpecialItemMatchTest and listener regressions.
- [x] **DOC-330** — Publish a local review report with test/build evidence and separate remaining live acceptance. No upload or production changes.

Evidence is a brownfield regression review; no historical test-first claim is made for implementation already written during this audit.

Validation: Market 806 tests, 0 failures/errors, 7 skipped; architecture checks and Detekt passed; local shaded review build succeeded. Companion LumaGuilds API/bank suite: 41 tests, 0 failures/errors/skips, local build passed. See docs/reported-bug-fixes.md for remaining live acceptance.

## SPEAR check refinement (2026-10-04)

- [x] **STALE-335** — REQ-321: investigate ticket bug-0406 stale members after expired-stall repurchase. Existing canonical ownership changes already clear roster/access on forfeiture and award. Added a repurchase regression and passed 92 ownership/lifecycle tests; production build, stall48 data, WorldGuard and intended current members remain unverified. No automatic purge or production repair authorized/performed.

- [x] **CHAT-334** — REQ-334: reproduced the legacy broadcast leak before implementation (5 focused tests, 2 failures), then passed the full 817-test suite (7 skipped) and Detekt. Pending input is claimed before LOW broadcasters, server-thread callbacks and Paper fallback are preserved, and duplicate callbacks are prevented. Exact-head hosted results and live acceptance remain separate; no production changes.

- [x] **SIGN-333** — REQ-327: verified the reported price-only edit from 3 to 5 through management persistence and the production timer refresh, asserting actual sign price text with unchanged stock; all 24 focused management/listener tests passed. The implementation is already pending in PR #197; production adoption/live acceptance remains unverified.

- [x] **FRAME-332** — REQ-332: proved failing defaults and shared-total behavior before implementation; 811 tests passed (7 skipped), architecture checks and Detekt passed. Configurable finite/zero limits and other entity checks are retained; defaults and evidence updated. Exact-head hosted checks and live acceptance remain separately pending; no production configuration was changed.

## Guild-shop XP (REQ-342)

See [guild-shop-xp.md](guild-shop-xp.md) for policy, payment boundary, journal states and SPEAR evidence.

- [x] **SHOP-XP-SPEC-342** — approved configurable limits and excluded purchase paths in docs/guild-shop-xp.md.
- [x] **SHOP-XP-ENGINE-342** — durable sale journal, pre-payment quote, completed-only replay and atomic companion consumption.
- [x] **SHOP-XP-ARCH-342** — domain ports and actual companion artifact / isolated classloader contract.
- [ ] **SHOP-XP-REFINE-342** — final full-suite/Detekt after current #197 authority and MariaDB fixture updates; exact-head hosted checks/review.
- [ ] **SHOP-XP-RELEASE-342** — merge/release companion; update CI runtime pin/hash and require contract execution; verify canonical combined build/pins, MariaDB/staging/player acceptance. No production changes.
- [x] **REFINE-331** — REQ-323/326/329: earlier complexity findings resolved; exact published head `52470817` passed Codacy with no annotations. Regression/architecture tests and Java-21 Detekt passed with the released companion runtime. This does not close hosted build approval, MariaDB Docker execution, human review or production acceptance gates.

## Production correctness review (2026-10-07)

- [x] **DB-337** — REQ-326/311: reproduced six MariaDB setup failures caused by the missing auctions baseline, corrected the V027 fixture and expected migrations 28/29/30, and proved personal bid preservation, guild funding reload and migration rerun behavior. Seven native MariaDB 11.8.3 cases passed without skips; clean canonical suite found 821 cases with zero failures/errors and eight skips, including the seven Docker-only cases separately exercised natively. ShadowJar, architecture checks and Java-21 Detekt passed. Hosted Docker execution remains pending. No production schema operation.

- [x] **LOCK-336** — REQ-335: reproduced personal/guild confirmation after a moderation reservation (five focused cases, two failing before the guard); all five pass in the final full suite. Clean full build against checksum-verified released Guilds 3.0.23: 820 tests, zero failures/errors, seven skips; shadowJar and Java-21 Detekt passed. Existing durable repository lock/revision fences remain unchanged. Hosted checks, installed companion provenance, network integration and client acceptance remain separate gates; no merge or production operation performed.

- [x] SEARCH-377 - REQ-377/378/379: implement shared expanded catalog, explicit selectors, compatibility, completions and paired adapters. Three focused tests failed before engine changes, then passed; final 906-case canonical suite, architecture and Detekt passed; interactive lookup proof generated. Hosted review/approval and client acceptance remain separate. See expanded-search-verification.md. EARS/state helpers absent.

- [x] FINDER-381 - REQ-381/382: configurable private selected-stall outline and arrival phase; manual SPEAR evidence in finder-outline-verification.md. Initial direction-only planning surface ran three new tests with three failures and zero errors/skips; 17 focused checks pass. Clean 925-case build plus final 927-case suite after two Nexus configuration tests passes with zero failures/errors and eight unchanged external skips; architecture and Java 21 Detekt pass. Interactive mobile preview accompanies the change. Hosted approval/review and native Java/Bedrock acceptance remain separate gates; source implementation is complete.

- [x] STALL-ACCOUNTING — REQ-384, REQ-385 and REQ-383: approved FIFO attribution and read-only contributor/gross-sales reports, conservative unknown stock, durable ordered observation delivery, date windows and optional server-local CSV.
  - Tag: TDD; Evidence: docs/stall-accounting.md. Full paired clean suite: 895 tests, zero failures/errors, 12 unrelated skips; new native MariaDB accounting case executed without skips. Detekt passed on analyzer Java 22, bytecode/tests on Java 25/Paper 26.2. No local EARS/state helpers exist; manual records maintained. Exact-head hosted results, canonical dependency integration and real client acceptance remain separate. Payouts, XP and production remain unchanged.

- [x] FINDER-386 — REQ-386/387 source implementation and authorized TEST deployment: private locator transport, namespaced existing stall icon, resource-pack/Bedrock fallback, destination feedback, persistent mode preference and existing guide lifecycle. Manual SPEAR evidence: finder-locator-verification.md. Full 1,032-case suite, architecture, Detekt and focused refinement checks pass. TEST `.2` is active with offline backup and downloaded icon verified. Native selected-marker appearance/privacy, ordinary-player permission testing, human review, merging and production remain separate gates.

- [x] FINDER-386 privacy correction: suppress native player and other waypoint tracking with a per-recipient active-stall allowlist; preserve explicit command/search-result start and all cleanup paths. Evidence and remaining native acceptance gates: finder-privacy-verification.md. Interactive mobile preview includes idle, arrival, cancel and expiry states.

- [x] FINDER-COMMAND-387 — Repair the native-acceptance `/shop trail stop` dispatch failure with explicit stop/mode routes and a real Nexus registrar regression. The five-case native Java 25 run produced three expected failures before the adapter correction and zero failures/errors/skips afterward. Manual SPEAR evidence: finder-privacy-verification.md. Existing permissions, player scope, lifecycle service and mode semantics are retained; final-head CI and new-build native client validation remain separate gates.

- [x] FINDER-388/389 — source implementation: bounded route graph and moving clustered pulses/intensity; private glowing beams, exact sign and cleanup. Final 1,045-case suite, architecture, shadowJar/JaCoCo and Java 22 Detekt pass; 14 external skips remain. Mobile interactive preview published. Manual SPEAR evidence in finder-enhancements-verification.md; local EARS/state helpers absent. Exact-head CI/TEST receipt is recorded in the PR handoff; native appearance/privacy, route survey and ordinary-player acceptance remain separate.

## Ownership access recovery — bug-0406 follow-up (2026-10-19)

- [x] Spec: inspect authoritative main 57704f1 and ticket 406; ordinary award already clears DB members.
- [x] Evidence: read-only comparison of the 2026-10-18 database backup and 2026-10-19 saved WorldGuard regions shows stale solo ACLs; stall48 itself is clean in that backup. These are different capture times, not live client proof.
- [x] Prove: both actual delayed-startup regressions failed before the recovery change; both former-owner member-grant/save-failure regressions failed before authority/write-order changes.
- [x] Engine: share lifecycle-aware access reconciliation; deny forfeited/held management; fence member mutations and persist before grants; preserve moderation and current members.
- [x] Arch/refine: 1041 local tests (0 failures/errors, 14 environment-dependent skips), shadowJar and Java-22 Detekt passed; tested source prepared for PR delivery with hosted exact-head CI/review and live acceptance tracked separately. No production repair or deployment authorized.

No repository-local EARS validator or SPEAR state helper was found; requirements, this task record and verification evidence track the workflow manually.

# Native management UI corrections (2026-10-30)

- [x] **OWNER-DISPLAY-395** — REQ-395: reproduce and correct native owner-list component debug status and BUY sentinel stock; preserve localized styling/templates, finite stock arithmetic, admin stock, navigation and trade policy. Evidence: actual TEST screenshot34 and Roundtable2977; `OwnedShopsMenu.describeIcon`, `ShopDisplay.tradesAvailable`, bundled `lang/en_US.yml`; on-disk Nexus `LangService` bytecode confirms parsed placeholders call `Object.toString`; existing `ShopManagementPaginationTest` and `ShopTutorialLocaleTest` demonstrate MockBukkit GUI and real locale adapters. Uses existing `net.kyori.adventure.text.minimessage.MiniMessage`, `net.badgersmc.nexus.i18n.LangHost`/`LangService`/`Locale`, `EnthusiaMarketLang`, InventoryFramework, MockK, MockBukkit and JUnit fixtures. No new dependencies or companion API changes. Native acceptance of the corrected build remains separate. Manual SPEAR record: owner-display-verification.md (repository-local EARS/state helpers absent).

- [x] MARKET-15 / REQ-390/391/392 spec and native failure evidence: bare-delete parse failure, stale SELL results after BUY filter, raw trust boolean.
- [x] Engine/architecture: explicit no-argument command route; filter-transition-only empty-menu closure; localized trust labels. No schema, economy, companion API or permission policy changes.
- [x] Refine implementation: actual-registrar/GUI regressions and responsive interactive preview; first hosted suite identified the help contract's single-handler assumption, now corrected for valid overloads. Evidence: native-ui-fixes-verification.md.
- Hosted delivery gate: final-head canonical build, test counts and actionable review results are recorded on [PR226](https://github.com/BadgersMC/EnthusiaMarket/pull/226); source completion alone does not establish this gate.
- [x] Separate acceptance: authorized TEST activation and native pass2529 verified all three fixes; pass2549 verified 91-entry management pagination and zero-stock feedback. See market-release-acceptance.md for exact pins and limits.

## Trust command shorthand follow-up (REQ-393)

- [x] Spec/prove: pass2549 reproduced the advertised player-name-only trust command failing while explicit `menu` worked; current canonical main and clean ongoing PR head rechecked.
- [x] Engine/architecture: explicit no-mode trust overload delegates to the existing menu path; preserve explicit modes, resolver, permissions and confirmation boundary.
- [x] Refine authored: real registrar regression covers shorthand, explicit modes, invalid input, permission and console paths. Evidence: trust-command-verification.md.
- [x] Verify source615fff9 canonical CI41115116315, required checks and hash-pinned artifact13004399521; CodeRabbit skipped the draft and human review remains outstanding.
- [x] Deploy to TEST under fresh ownership acknowledgments and verify the shorthand with FainNeito, pass2556. Menu canceled without Confirm; database/config unchanged. Production unchanged.
- [ ] Complete the remaining scoped native acceptance and review/release gates in market-release-acceptance.md; do not treat historical passes or automated tests as current-client acceptance.

## History default-page registration follow-up (REQ-394)

- [x] Spec: preserve the advertised optional history page and existing date/filter/authority semantics.
- [x] Prove: four omitted-page forms failed through the actual pinned Nexus registrar; explicit-page, permission and argument cases passed. The previous test checked path presence only.
- [x] Engine/refine locally: four explicit page-one adapters; 15 registrar/history/date/help cases passed without skips. Evidence: history-command-verification.md.
- [ ] Inspect exact-head canonical CI/review and separately deploy/verify the history correction on TEST; the activated934279 build does not contain it.

## Auction stall dimensions (REQ-397)

- [x] Spec: user approved showing dimensions and volume in auction results; region bounds are inclusive and may be a polygon's bounding box, so label bounds/volume accurately rather than claim usable interior.
- [ ] Prove/refine: verify 5 × 5 × 10 = 250, negative coordinates, one block, missing/invalid bounds and overflow; resolve Bukkit/WorldGuard on the main render thread. Build, hosted checks and live Java/Bedrock acceptance remain separate; manual evidence because project-local EARS/state tools are absent.

## Finder BUY result presentation (REQ-396)

- [x] Spec/prove: native TEST screenshot `11-search-guild-buy.jpg` showed a non-admin BUY shop called In Stock with Unlimited trades, and an existing server locale override named the mixed list Shops selling. Bundled default title is already neutral, so changing only the bundled existing key cannot fix the observed override. Keep the old key/file intact and introduce a separately customizable neutral results key.
- [ ] Engine/refine: render BUY as buying with a capacity/funds check; preserve admin and finite stock behavior and all search/transaction semantics. Add real locale GUI regressions and an interactive mobile preview. No project-local EARS/state helpers exist; maintain manual evidence.
- [ ] Run appropriate tests, exact-head hosted checks and review. TEST/Bedrock/client acceptance remains separate; do not claim it from static or mocked tests.

- [ ] **GUILD-STALL-CAP** — guild stall cap with LumaGuilds prestige bonus (REQ-399)
  References: REQ-399, LimitResolutionService.canClaimForGuild, StallBuyoutService.enforceGuildLimit, AuctionLifecycleService.guildClaimDecision, OptionalGuildPrestigePerkLookup
  Tag: TDD

- Source and regression evidence: [finder-buy-display-verification.md](finder-buy-display-verification.md).

## Stall of the Week

- [x] Bind the display to the website award and verify pending, complete, empty, invalid-week and unavailable responses.
- [ ] Verify the paired website and plugin on TEST with a completed sale and a placed hologram.
- [x] Recover a legacy solo stall owner by UUID from the server profile cache. TEST stall 12 reproduced the missing-name case with a saved profile for the exact stall owner UUID. The fallback preserves the existing incomplete-coverage signal for unknown owners.

## Stall command completion

- Wire registered stall arguments and related auction, access and reporting inputs to Brigadier suggestions. Verify live directory changes, prefix replacement, scoped confirmation tokens and report routing with regression tests. Native-client acceptance follows deployment.

## Player stall finder

- Add public stall browsing, ID suggestions and shop-independent region guidance. Verify an empty stall can start and stop the shared finder session. Client acceptance follows TEST deployment.

- REQ-271 sellback boundary regression. Restore saved blocks, including air, only inside the current WorldGuard stall and the saved schematic. A legacy rectangular snapshot must preserve the notch of an L-shaped stall. Local adapter test covers the exact set of block writes. TEST acceptance requires an interior control block and an exterior support, filled item frame and drop check.
- TEST follow-up: FAWE normalized the capture and the initial absolute-coordinate restore rejected the live sellback. Translate zero-based clipboards of matching dimensions to the stall minimum before the destination boundary check. Refuse an ambiguous resized local snapshot.
- TEST runtime follow-up: FAWE 2.16.1 reuses mutable region iteration coordinates. On the installed FAWE JAR the zero-origin regression failed before the source and destination positions were separated and passed after. The previous live rehearsal recorded zero drops and removed the fixture but left the interior stone.

## Stall visitor blacklist on ownership loss

- Verify SQL and cached visitor access after ownership transfer, emergency auction, sellback, refund rollback, and startup with legacy settings. Check a second stall held by the same manager retains its settings.
- Emergency auction shop previews (REQ-013/319). When rent forfeiture opens an emergency auction, Market shall capture the former tenant's publicly searchable listings before cleanup. While the auction is open, the stall purchase sign and `/em preview <stall> [page]` shall show the saved offers in pages of five. Previewing shall never move items or money. Auctions without recorded listings show an empty state. The SQLite persistence and purchase-sign regressions exercise this contract. Native TEST acceptance is pending.
- [x] **STALL-REGION-EDITOR-410** — implemented in-game irregular polygon selection, usable-air height bounds, private preview, explicit save confirmation, and WorldGuard metadata preservation. Focused geometry tests passed; full suite: 1,192 tests, 0 failures/errors, 14 skipped; shaded JAR built. Detekt still reports eight existing findings outside the editor files. Manual SPEAR evidence: `stall-region-editor-verification.md`. Build/TEST installation and native-client acceptance remain pending.
- [x] **STALL-AIR-VOLUME-411** — current fork main already replaces the flat prism with disjoint WorldGuard cuboids matching roof-shaped air columns. This update preserves that logical-stall representation and validation.
- [x] **STALL-MULTIFLOOR-413** — support independently marked floor outlines whose union becomes one stall air volume, including an upper footprint outside the first floor. One shared top height and one preview/confirmation apply to the whole volume. Two scanner regressions cover an upper overhang and overlapping-air deduplication; full suite: 1,277 tests, 0 failures/errors, 17 skipped. Detekt and shadow JAR passed. Manual EARS/state helpers were not present.

## Upstream release reconciliation (2026-11-27)

- [x] Spec/source audit: combine fork `main` (39bc541a), emergency auction shop preview (55abd072), and irregular stall-region editor (9198b428) into the open upstream release candidate based on PR #226 head 2a1019ab. Preserve the upstream release branch's `/em list`, suggestion wiring, and Balanced locale work where merge conflicts overlapped.
- [x] Prove/refine: resolved the Codacy annotations reported on the combined PR #226 head by separating permission registration and maintenance messaging, simplifying polygon/editor/WorldGuard validation, extracting emergency listing tests, and reducing the mapper, preview, schematic and test helper findings. Emergency auction listing capture remains transactional with auction creation.
- [x] Local verification: `test detekt shadowJar -PuseMavenLocal=true` passes on Java 22 analyzer + Java 25 toolchain; 1,269 tests, 0 failures, 0 errors, 17 skips. `git diff --check` passes. Initial Java 25 Detekt launch failed before analysis; supported Java 22 analyzer run is green.
- [x] Hosted exact-head checks passed on `cc08b58e`: build, security, Codacy (zero findings), Markdown, frontmatter, strict docs build and diagnostics. CodeRabbit was skipped because this repository requires manual review. Upstream maintainer review is still pending; no PR was merged and no server was changed.

- [x] **STALL-REGION-LIFECYCLE-415** — reject overlapping stall air volumes; add `/em region delete` for unowned, unreferenced Market stalls and exact WorldGuard pieces. SQL refusal and overlap geometry are regression-tested; live Build cleanup/deployment remains separate. See `stall-region-lifecycle-verification.md`.
- [x] **STALL-REGION-AUDIT-416** — add a read-only `/em region audit` to identify existing overlaps between stacked stall interiors and report any legacy geometry that exceeds the safe scan budget. Future region previews/confirmations continue to reject overlapping blocks. Local geometry and command-registration tests pass; live Build audit and repairs remain separate. See `stall-region-overlap-audit-verification.md`.
- [x] **STALL-REGION-AUTO-TRIM-417** — preview-time editing automatically trims only draft blocks already protected by another stall, reports the removed block count, rejects fully consumed interiors, and pins confirmation to the exact previewed geometry. Existing stall regions remain unchanged. Kotlin compilation, exact-head hosted tests/package, quality diagnostics, security scan and `git diff --check` pass; in-game acceptance remains pending. See `stall-region-auto-trim-verification.md`.

- [ ] **FINDSTALL-418 / REQ-418** — guide to the nearest point in the full region and finish when the player enters any exact region piece; use the bundled waypoint artwork as the fresh-install style and document the Nexo/config update required for existing deployments. Kotlin compilation and `git diff --check` pass; tests were not run. Hosted review, TEST pack/config activation, and native locator appearance remain pending. See [verification](findstall-region-locator-verification.md).

- [x] **AUCTION-BATCH-419 / REQ-419** — optional positive `batchSize` on `/em auction startall`, deterministic stall-ID ordering, fill batches despite skips/errors, and report unprocessed candidates. Implemented, numerically ordered, and verified with focused regression plus combined clean suite (1,290 tests, 0 failures/errors, 17 skips). Hosted exact-head checks pending.

- [x] **STALL-PRICE-IMPORT-420 / REQ-420** — apply a complete validated stall purchase-price sheet atomically to all bound purchase signs. Importer and complete 50-stall schedule are implemented; local build and tests pass. BUILD schedule coverage and runtime command readback pending deployment.

- [x] **RENT-ACQUISITION-PRICE-421 / REQ-421** — make the original acquisition amount the daily rent, renewal charge, warning amount, and sellback proration; display the same amount on purchase signs and player/guild stall summaries. Preserve legacy rent fields for stored-data compatibility. Local clean test/shadow build and focused rent regressions pass; PR and hosted checks pending.

## Locator pack status (REQ-422)

- [x] Track server pack requests and client status by player and pack UUID in both protocol phases; preserve decline/failure fallback and cleanup.
- [x] Prove packet/HUD regressions and full local suite; review packet threading, privacy and lifecycle.
- [ ] Complete hosted checks, merge, canonical release and BUILD activation with requireResourcePack restored.

## Capitalized category suggestions (REQ-423)

- [x] Format category suggestion words with initial capitals, preserving enum material names, canonical keys and case-insensitive parsing.
- [x] Regression: three assertions failed before the implementation; completion/query and Brigadier registration checks pass after the change.
- [x] Review pure application helper scope and add interactive preview. Native client acceptance and deployment remain separate. No project-local EARS/state helper is available.

- [x] Market code audit follow-up. Preserve unsettled emergency auctions, commit terminal stall release with auction settlements, use purchase sign floors for sized batches, and correct vertical finder targets. Add focused transaction, pricing and geometry coverage. Record build evidence in verification.

## Organized stall access menu (REQ-424)

- [x] Fixed layout: content rows 0-4, footer tabs and page controls on row 5; arrows only when paged.
- [x] Grouped visitor and ally toggles with Allowed/Blocked indicators below each; coloured potion or empty bottle per effect; empty-state notes.
- [x] Layout and label-parity tests (`StallAccessLayoutTest`).
- [ ] Hosted checks, merge, and an in-game look on BUILD/TEST.

## Visible shop item names (REQ-425)

- [x] Trace renderer use in sign placement, shop creation, admin repair, and stock refresh.
- [x] Fit a one-line item label alongside the quantity and fall back to the saved material for empty display names.
- [x] Add regression coverage and an interactive sign comparison.
- [ ] Verify the updated sign in a Minecraft client after activation.

## Stall base rent and readable deadlines (REQ-426, REQ-427)

- [x] Separate the auction acquisition amount and the stall rate used by signs, warnings, and renewals.
- [x] Backfill existing rates from durable sign and auction records, preserve acquisition and rent history, and add a migration regression.
- [x] Format dates and elapsed durations at the chat presentation boundary and document them with an interactive preview.
- [ ] Verify the stall sign, renewal debit and notices in a Minecraft client after activation.

## Batch auction notices and stall-name bidding (REQ-428)

- [x] Broadcast one notice after a successful batch with the actual count, duration and auction browser shortcut.
- [x] Show stall names in player bidding suggestions and clickable sign prompts. Remove outdated sellback wording.
- [x] Cover successful, empty and rejected batch notices and the clickable stall-name bid suggestion.
- [ ] Verify the announcement and sign interaction in a Minecraft client after activation.


## Shop creation in subdivided stalls (REQ-431)

- [x] Compare the production WorldGuard geometry with the 50 registered stalls in the auction preflight snapshot.
- [x] Route sign-text and menu creation through a shared lookup and cover subdivided, standalone and unregistered regions.
- [ ] Verify creation and shop access in a Minecraft client after activation.


## Guild bidding by personal stall owners (REQ-433)

- [x] Enforce the rule before guild escrow and at settlement.
- [x] Cover personal bidding, an eligible teammate, an on-sale tenancy and refund after a change in ownership.
- [ ] Verify rejection and allowed teammate bids in game after activation.

## Stall ownership conversion (REQ-430)

- [x] Define which owners can convert and protect existing refundable rent.
- [x] Add the confirmation command and preserve shops and tenancy through a guarded ownership change.
- [x] Carry prepaid periods in both directions, record a 24-hour cooldown in the conversion transaction, and queue converted-stall sellback refunds to the original payers.
- [ ] Verify player interaction on a running server after activation.


## Editable stall floors (REQ-432)

- [x] Add a floor-only editing command for registered stalls.
- [x] Select and preview one exposed layer using the existing interior boundary.
- [x] Apply the floor independently and preserve existing regions and shop access.
- [ ] Verify with a furnished stall and a player on a running server after activation.

## Guild-name bidding suggestions (REQ-429)

- [x] Reproduce UUID completions with eligible guilds containing a single-word and a multiword name.
- [x] Complete names using the command's own argument grammar and retain ID and omitted-guild input.
- [x] Verify suggestion replacement, argument parsing, and the existing bid command flow in automated tests.
- [ ] Verify the suggestions in a Minecraft client after activation.

## Outbound sales delivery

- [x] Share the existing v2 public projection between the HTTPS publisher and loopback reader.
- [x] Use signed checkpoint discovery and page requests with a dedicated key.
- [x] Verify stale generation rejection and resume after a committed page loses its response.
- [ ] Configure and verify the reviewed paired release on an authorized server.

## Staff stall inventory inspection (REQ-434)

- [x] Reproduce the missing inspection route through the Paper command scanner.
- [x] Add a scoped staff preview and log successful inspections.
- [ ] Verify a blacklisted Helper, a staff member with the inspection grant, and a regular player on a running server after activation.

## Staff Mode entry to blacklisted stalls (REQ-435)

- [x] Reproduce denied movement with an active Staff Mode session.
- [x] Check the live Staff session for entry through a confirmed blacklist.
- [ ] Verify walk-in, teleport, and ejection when Staff Mode ends on the Market server after activation.

## REQ-436 - Owner mob buckets

- [x] Add and persist the default-on setting under /stallaccess settings.
- [x] Filter player releases by current owner or guild stock rights and editable stall interior.
- [x] Keep the original WorldGuard spawn policy for unpaired spawns and check stall caps before emptying.
- [ ] Verify the player-click flow on a staging client before activation.

- [x] Reproduce the waterlogged split at a stall wall and verify both wall directions, in-stall release and collision lift with the corrected policy.

- [x] Cover a Market parent that denies ordinary spawns. A WorldGuard 7.0.21 fixture reproduced the bucket cancellation on the 1.0.101 baseline (run 20261210T031059Z-5405754b2e). Regression coverage includes a same-priority independent deny and direct stall deny.

The candidate passed the inherited-region scenario on Paper 26.3 with WorldGuard 7.0.21 (run 20261210T031536Z-da437aca9a). The fixture exercised a released fish, a waterlogged in-stall release, both boundary directions, a collision lift, a same-priority independent spawn denial, an unpaired spawn, visitor access and the owner toggle. This isolates the protection decisions without a live player click.

## Saved potion-only stock comparison

- [x] Run a native barrel fixture using the production matcher and real listing serialization.
- [x] Preserve existing strict fields while comparing the saved and stocked variants on copies.
- [ ] Obtain hosted CI and verify the affected listing with an ordinary player after authorized activation.

- [x] REQ-437 Verify BUY command, navigation, editor persistence and live single/batch cap enforcement.
