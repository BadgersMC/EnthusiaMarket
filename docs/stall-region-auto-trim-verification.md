# Stall-region automatic overlap trimming — REQ-415

## Spec

When an operator previews a stall interior that overlaps another canonical stall region, remove the shared blocks from the edited draft only, report the count, and leave existing regions unchanged. Reject a draft if no usable interior remains. Confirmation must save the exact geometry shown by a still-fresh preview.

## Prove

The Market editor previously rejected an entire draft when any air-volume cuboid intersected another stall. The supplied in-game screenshots show the stacked-stall scenario and the overlap rejection during editing. The fix is limited to the preview/validation path; it does not alter another stall or run a global cleanup.

## Engine and architecture

The writer scans the selected air blocks, filters out blocks contained by another canonical stall root or air piece, then generates cuboids from the remainder. It reports the number removed and rejects an empty result. The editor snapshots preview cuboids and trim count; confirmation revalidates them and refuses to save if either changed. This stays in the existing infrastructure adapter/editor boundary and preserves the WorldGuard save/rollback path.

## Refine

Base: fork `main` `716561ba913506b0a4a3aa864cb6c4f0aa69847a`; implementation branch `codex/stall-auto-trim`.

`compileKotlin -PuseMavenLocal=true` passed using the local Nexus build and LumaGuilds 3.0.39 jar at `EnthusiaMarket-merged-build-54a681b/libs/LumaGuilds-3.0.39.jar`. A first compile attempt omitted that jar and failed on unresolved LumaGuilds API symbols; the corrected invocation compiled successfully. Exact PR-head CI passed the full `test shadowJar jacocoTestReport recordTestArtifactDependencies` job, the security scan, and quality diagnostics; the specialized repository, MariaDB, companion-runtime, and artifact-manifest gates also passed. `git diff --check` passed. No tests were added. Build deployment and native-client acceptance have not been performed.

No project-local EARS/state helper or SPEAR skill was found; requirements, tasks and this evidence record are maintained manually.
