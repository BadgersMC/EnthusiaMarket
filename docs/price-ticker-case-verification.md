# Market search sale history

When a material search has completed SELL transactions in the previous 24 hours, the ticker shall include matching stored material names regardless of case. It shall preserve quantity weighting, exact material matching, and the existing trend windows. Existing transaction rows need no rewrite.

- Baseline: the recorder stores lowercase Minecraft material names. The ticker queries uppercase names against a case-sensitive SQLite text column.
- Acceptance: a diamond search shows the weighted average and sample count for lower- and uppercase diamond sales. Diamond blocks, BUY transactions, and sales outside the current window do not enter the average.

The regression executed on Java 25 with the pinned LumaGuilds 3.0.39 dependency. Before the SQL change it returned 50.0 from one sale instead of 25.0 from both. The lookup now normalizes the stored material name inside the existing aggregate query. The query remains read-only and preserves its date bounds and SELL filter.

The in-game tooltip preview uses regression fixtures. Production client acceptance is pending. This checkout has no project-local EARS or SPEAR state helper.
