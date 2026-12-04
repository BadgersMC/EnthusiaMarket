# Locator pack-status correction (REQ-422)

## Scope and observed failure

BUILD v1.0.72 showed a gold fallback after the correct Nexo pack had loaded. The published pack contains the `enthusiamarket:stall` waypoint style and original texture SHA-256 `68b3891b45659cab82eaa3d6f2e976353ff9d2d8afeffe8f428a4711346ce200`. Temporarily setting `requireResourcePack: false` made the native artwork appear; this isolates the old Bukkit latest-status gate. It does not prove which pack manager consumed or superseded that status.

## SPEAR and implementation

Spec: REQ-422. Prove: new state regression first failed compilation because FinderPackState did not exist (`proof-red.log`). Focused locator suite passed after implementation. No historical behavioral red result is claimed.

The optional PacketEvents adapter observes outbound requests/removals and inbound status in configuration and play, including consumed/cancelled inbound status. State is connection-local, keyed by player UUID and requested pack UUID, bounded to 32 packs per player, and synchronized per player through ConcurrentHashMap.compute. No Bukkit calls occur on packet threads and no pack packets are cancelled or rewritten. Only known successful requests grant availability. Unrelated results do not erase loaded packs. Same-ID replacement, failure, removal, disconnect and adapter shutdown clear availability. The original Bukkit behavior remains for sessions with no observed request. Like the existing policy, this checks a loaded server pack, not its contents; operators must install the artwork add-on.

Architecture: infrastructure owns packet types and Bukkit integration; domain/application remain unchanged. PacketEvents 2.14.0 wrapper signatures were checked from the actual cached dependency. Nexus is pinned to `057836befb9e35aa252cf90104030ec86f28b33f`; official LumaGuilds 3.0.39 SHA-256 is `3ca71cc1adc2b3b69565755d25f0a5a2241b52163e41a08b005f7c50acbb65f1`. BUILD retains its existing companion runtime; this change introduces no companion calls.

Project-local EARS/state helpers and a separately installed SPEAR skill were not found; requirement/task/evidence files provide the manual record.

The existing interactive visual preview remains https://enthusia-stall-locator-preview.awareyak.chatgpt.site/ (responsive simulation, sign-in required). Artwork/layout are unchanged; native post-deployment acceptance is separate.

## Delivery

Java 25 full test/shadowJar passed: 1299 cases, 0 failures, 0 errors, 17 environment skips; architecture tests executed. The first full attempt lacked LUMAGUILDS_JAR and was superseded by this correctly configured run. Java 22 Detekt reports four pre-existing region-editor findings, none in changed source. git diff --check passed. Exact-head hosted checks, canonical release and BUILD activation remain pending. BUILD must restore `requireResourcePack: true`, resend Nexo's published pack after activation, and confirm native appearance.
