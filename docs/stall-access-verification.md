# Owner-controlled stall access

## Spec

REQ-373: WHEN an owner or authorized stall manager edits stall settings THE SYSTEM SHALL persist bounded visitor flags, per-player blacklists, selected potion-effect blocks and per-allied-guild capability grants, while rejecting locked or stale ownership mutations.

REQ-374: WHILE an access policy is active THE SYSTEM SHALL enforce it at entry, shop transactions, safe interactions, inventory/stock/price access and item pickup; blacklist denials SHALL override allied grants. Grants SHALL require a current alliance and SHALL be off by default. Allied access SHALL NOT grant building, stall ownership, policy management, shop deletion or trust delegation.

REQ-375: WHILE a selected effect such as invisibility is blocked inside a stall THE SYSTEM SHALL suppress an existing effect and reject incoming blocked effects, restoring only unexpired remaining duration on exit and preserving other effects. Death SHALL discard suppressed effects; disconnect/disable SHALL restore appropriately without extending duration.

REQ-376: WHEN ownership changes THE SYSTEM SHALL prevent the prior owner's flags/blacklists/allied grants from applying to the successor, and SHALL maintain ordinary/moderation authorization and persistence failure boundaries. Event hot paths SHALL use a mutation-maintained cache rather than repeated SQL.

User authorized owners/managers to blacklist and edit flags through guild menus; specifically called out invisible visitors stealing drops during restocking. Specific allied guilds/capabilities are selected by managers and off by default. Reviews are explicitly deferred; resets remain excluded. Base main 14351db plus prerequisite #197 7d7e54a. Companion Guilds menu/API delivery is a separate reviewed PR. Local EARS/state helpers absent; this manual requirement/task record uses SPEAR.

## Tasks

- [x] Inspect ownership, moderation, WorldGuard, trade and Guilds contracts.
- [x] Implement ownership-bound policy storage, cached enforcement and authorized UI/commands.
- [x] Implement selected-effect suppression with duration/lifecycle conservation.
- [x] Add opt-in per-ally capability configuration and optional current-alliance companion API.
- [x] Prove permissions, blacklists, ownership transfer, stale saves, persistence rollback, effects and actual GUI/transaction paths.
- [x] Complete supported local builds/architecture, inspect hosted reviews and prove pending-stack compatibility.

Local proof: five initial persisted policy cases plus existing listener/management contracts passed. Existing invisibility suppression/restoration and expiry tests passed against MockBukkit. The initial full Java 25/Paper 26.2 suite passed 828 cases with eight environment skips. The expanded full suite exposed a trustAll fixture/contract regression; retaining its existing no-refetch behavior while filtering current deletion authority corrected it. Expanded focused policy, rollback/uncertain-commit, trade, allied-management, effect and existing management cases pass. Final combined source rehearsal follows before handoff.

Settings use a separate portable SQLite/MariaDB table (V034; V031-033 reserved by pending history/XP/accounting work). Writes fence ownership, settings revision and durable moderation reservation. Failed insert rollback retains the previous policy; uncertain commits deny access until durable command reconciliation succeeds. Ordinary writes and moderation release refresh the ownership cache; event checks perform no SQL. Rare authorized settings commands write synchronously. No native MariaDB settings test or real player acceptance is claimed.

Use `/stallaccess settings <stall>` or the Guilds detail shortcut (#216). Add a blacklist with `/stallaccess blacklist <stall> <player> true`; the menu removes existing entries. Managers select flags, blocked effects and per-guild capability grants. Invisibility blocks include already active effects; incoming splash/lingering potions remain off by default.

WHEN a visitor loses entry access while inside a stall, Market SHALL seek a safe, permitted landing near the stall in the same world. It prefers the current level and searches loaded chunks within 16 blocks horizontally and three blocks vertically. If it cannot find a landing, the player can leave normally while trading and pickup restrictions continue to apply.

The regression starts a visitor away from spawn without a saved entry point. A solid block obstructs the closest permitted tile, and the next tile is a safe exit. The previous listener only considered the saved position and world spawn. The fix keeps the search in the server listener and uses the existing stall entry check for every otherwise safe candidate. Native verification can use either the command or menu with a non-admin visitor in an occupied stall.

Selected effects are restored on exit, quit and plugin disable only for unexpired remaining duration; death discards the held effect. Abrupt process termination cannot run restoration callbacks and is not claimed as tested. Trail/search/warning work and this access work remain unmerged local review artifacts; no production change or stall reset.

Final delivery: reconciled Market #213 passed the clean 890-case suite with zero failures/errors and eight external skips, shadowJar/JaCoCo, architecture and Java-21 Detekt. Broader pending-stack rehearsal passed 972 cases, zero failures/errors, 14 skips. Current review threads are resolved/absent; Market hosted workflow approval is pending, while Guilds #216 hosted checks pass. See approved-features-delivery.md for tested commits and final artifact evidence. These task checks establish source implementation and local proof, not hosted build approval or production/client acceptance.

## Visitor access menu presentation

When a manager opens visitor access for a guild stall, the menu shall use the owning guild's selected background when the optional Guilds title service provides it. When no themed title is available, the menu shall open with its plain title. Each control shall use a vanilla item related to its function; Trade with shops uses Raw Gold. This change adds no access grants or persistence changes.

The Market build against the existing TEST Guilds JAR and 29 focused stall-access tests passed. The bridge tests cover an absent service, a registered service, and a provider that declines a title. The themed client appearance still needs TEST acceptance with both companion builds and the Guilds pack.

## Read-only staff inspection

Run `/stallaccess inspect <stall> <x> <y> <z>` with the chest or barrel's block coordinates. Market uses the stall's registered world. The block must be in a loaded chunk and belong to the named stall alone. For a double chest, use each block's coordinates to inspect its half.

Helper identity, the legacy Helper rank permission, `enthusiamarket.staff.inspect`, or `enthusiamarket.admin` grants inspection. The command works from outside the stall and with a blacklist in place. It opens a snapshot with inventory clicks and drags disabled. A successful open writes a `Stall inspection` line to the Market server log with the staff username and UUID, stall ID, world, coordinates and block type.

## Staff Mode entry

Staff with an active EnthusiaStaff session on the Market server can walk or teleport into a stall that has blacklisted them. The entry exception ends when Staff Mode does. If they are still inside, the normal entry check seeks a safe exit. The exception only applies to a current blacklist. Use the read-only inspection command to view stall chests or barrels during an investigation.

## Click inspection mode

`/stallaccess inspectmode` toggles click inspection. Helpers can use it outside Staff Mode. Other staff use it with an active EnthusiaStaff session. Right-click a chest or barrel in one registered stall with any held item, including a Staff Mode tool. Click inspection starts disabled and resets on logout. Market rechecks access on every inspection click.

Click inspection opens the same detached, read-only inventory and records the same successful-open audit line as the coordinate command. Its interaction denies both normal container use and item use. The off-hand event cannot open a second snapshot. Clicks outside stalls and ordinary clicks while the toggle is off follow their existing rules.

EnthusiaStaff gives container right-clicks precedence over its tagged-tool handler. The Market inspection listener consumes the container and item uses before opening the snapshot. Regression coverage includes Helper access outside Staff Mode, tagged tools, session loss, duplicate hand events, overlapping stalls and the read-only guards.

## Closed stall doors

In Staff Mode, stand next to a closed stall door or fence gate and **sneak + left-click** to pass through. The landing space must be clear, supported and within a loaded chunk. Market leaves the door closed and logs successful passage. Normal teleports, visitor door permissions and Staff Mode tool actions outside stalls retain their existing checks. Native player acceptance remains pending.

The tagged-tool regression failed on the previous inspection listener. It passed after the change, along with 25 focused tests covering both container types, Helper access without Staff Mode, door and gate passage, session requirements, blocked destinations and cancelled teleports. The Velocity command whitelist now allows the existing `/stallaccess` route. The Market code is awaiting deployment.

## Containers behind doors

`/stallaccess containers <stall>` lists the loaded chests and barrels belonging exclusively to that stall, including containers behind doors. Select **Inspect** to open the same read-only, audited snapshot. The list shows eight entries per page with links to continue. Selection rechecks permission, the stall, the block type, and chunk availability. Searching never loads chunks or opens doors. Active Staff Mode sessions and the coordinate command's existing permissions can use this list.

All 27 focused tests passed after adding the list, including command routing and a Helper lookup that emits a link for a barrel without opening any inventory and excludes an overlapping chest. The updated mobile simulation verified listing and inspecting a barrel behind a door. Native client verification remains pending.

### Manager blacklist feedback

When an edit would blacklist a current stall manager, the service shall refuse it before saving and the player shall receive the localized denial. This expected refusal shall not be logged as an uncertain settings save. Unexpected failures shall retain the existing warning and safe player message. Tests cover the refusal, persistence of the previous blacklist, localized feedback and preservation of genuine failure logging.

### Personal drops in protected stalls (REQ-374 through REQ-376)

When visitor pickup is off, a visitor may recover an item they personally dropped inside the stall. This does not grant ordinary pickup, depend on the owner being online, or change the owner's settings.

- Observe only successful player drops. The player and item must both be in the same single stall at drop and pickup. Recheck normal entry (not the Staff Mode inspection exception), blocked effects and the current ownership and moderation revision. Reject stale or reserved access.
- Track the live item entity, not its stack, name or thrower. An unobserved item, a newly loaded entity or an item from a previous listener session has no exception. No item metadata or player data is written.
- Let matching personal drops stack. Keep them separate from other players' drops and unrelated items. If a mixed merge proceeds anyway, discard both claims. Never undo cancellation by another plugin.

For isolated acceptance, disable visitor pickup in one occupied stall. Have visitor A drop two diamonds and then one, visitor B drop three, and leave four loose diamonds nearby. Only A's two stacks should merge. Each visitor should be able to recover exactly three diamonds; the four loose diamonds should stay on the ground. Repeat with a blacklist, a blocked effect, an overlapping stall and a change in ownership. Verify that ordinary pickup still works outside the protected stall.

`StallPersonalDropTest` exercises the event handlers and cached access policy. The local Leaf check uses synthetic server players and a fixture region, not the deployed WorldGuard layout or connected player clients.
