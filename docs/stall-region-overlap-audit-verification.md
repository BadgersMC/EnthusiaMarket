# Stall-region overlap audit — SPEAR verification (REQ-416)

## Spec

`/em region audit` reports overlaps already persisted in the configured Market world's canonical WorldGuard stall regions. It is read-only. New region previews trim shared interior blocks from the draft and leave existing regions unchanged. Vertically stacked stall interiors with disjoint Y ranges are not overlaps. Legacy region pairs that exceed the bounded exact-shape scan are reported as unverified, never as a clean result.

## Prove

The existing overlap validator protects newly previewed/saved geometry but cannot inspect or repair boundaries saved before that guard was introduced. A lower stall with an inclusive top height such as Y=200 can therefore retain blocks extending into an upper stall until its geometry is edited. Overlap allows the lower stall member's `build -g MEMBERS ALLOW` to authorize placement in shared blocks.

## Engine and architecture

The writer groups WorldGuard root markers and air pieces into logical stalls, ignores marker roots when pieces define the interior, then compares effective actual region shapes pairwise. Cuboid intersections use their exact block bounds. Legacy non-cuboid intersections use `ProtectedRegion.contains` within a global two-million-block audit budget; exhausted or oversized pairs are returned in `unverified`. The admin command requires the existing `enthusiamarket.admin.region` permission and reports bounded output. It changes no WorldGuard state or Market rows.

## Refine

Base: user fork `main`, `4d2b2a48c0088b980394e87b18da61a23750a086`. The current authoritative fork branch was fetched and clean before work; implementation is isolated in `codex/stall-region-overlap-audit`.

Focused verification: Java 25 Gradle `test --tests net.badgersmc.em.infrastructure.listeners.StallRegionOverlapTest --tests net.badgersmc.em.infrastructure.commands.WebsiteSyncCommandRegistrationTest -PuseMavenLocal=true`, with LumaGuilds 3.0.39 artifact SHA-256 `2a9f73b976fabb516071a38a852531b0a9d361fa513280952434fa8988470e1b`: 9 tests, zero failures/errors/skips. Cases cover a tall lower volume reaching into the upper stall, disjoint stacked volumes, naming existing overlapping pairs, bounded legacy polygons, and command registration.

Final local verification: Java 22 Gradle `test detekt shadowJar -PuseMavenLocal=true`, with the same LumaGuilds artifact: 1,288 tests, zero failures/errors, 17 skips; Detekt passed; shaded JAR built. Local unmerged artifact `EnthusiaMarket-1.0.0.jar` SHA-256 `630427E92DCCE60EE6B7DCA3901FC4944DDD9719B1496C17DB283BFF911124B4`. `git diff --check` passed. The repository has no local EARS/state helper; requirements, tasks and this record are maintained manually.

## Outstanding live evidence

The read-only Bloom Hub alias did not expose an EnthusiaMarket JAR and was not verified to be the requested Build server, so it was not treated as Build evidence. The screenshot confirms the stall29/stall30 placement symptom, but the current WorldGuard shapes and other live stall pairs have not been audited. Roundtable project inventory could not be read because its configured loopback SQL operation exited with code 2; a local pending coordination note was saved outside the repository. No live region was changed, no server was restarted, and no Build/player acceptance is claimed. After this source change is reviewed and deployed, run `/em region audit` on the verified Build instance, then repair only the reported overlapping boundaries through `/em region edit`, preview, and confirm.
