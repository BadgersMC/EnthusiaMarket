## Goal and evidence
Remove compressed player file reads from tick-thread website snapshots. Spark 1xcqZ3sFdQ sampled about 68 ms in offline names across six slow ticks.

## Approach and review
Resolve missing UUIDs in batches on the existing bounded website executor. Keep projection, online lookups and cache updates on the main thread. Defer full and incremental captures without dropping the pending stall. Prefer recent joins over late results. Bound the cache at 8192 entries with one hour positive and one minute negative retention. Yield between stock refreshes after a soft 2 ms budget, preserving the cursor and cycle flush.

## Verification
Base 64e7c62b. Original projection failed the offline read regression guard. Java 25 offline Gradle test and shadowJar passed with 1448 passed, 18 skipped. Used local Guilds 3.0.53 and an init script prioritizing declared Gson 2.11. Tests include pending name delivery, join races and capture generation. After rollout compare website owners, stock and another slow tick profile. Single shop work can still exceed the soft budget.
