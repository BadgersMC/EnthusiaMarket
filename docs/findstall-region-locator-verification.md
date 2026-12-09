# `/findstall` region arrival and locator artwork — REQ-418

## Spec and implementation

`/findstall <stall>` previously selected the nearest outline vertex and treated being within three blocks of that single point as arrival. It now points to the nearest point of a stall footprint. The WorldGuard adapter preserves separate cuboid air-piece volumes, and the tracker recognizes arrival inside any of those volumes before applying the normal destination range cutoff. Ordinary shop guides retain their existing point-based arrival behavior.

Fresh plugin configuration now selects `enthusiamarket:stall`, whose artwork is included in the Nexo add-on. Existing config files retain their saved `minecraft:default` value; after installing and publishing the add-on, operators must set `finderTrail.locator.style: enthusiamarket:stall`. Players without an accepted server resource pack continue to receive the vanilla fallback.

## Local evidence and limits

- Kotlin `compileKotlin -PuseMavenLocal=true` passed against the available LumaGuilds 3.0.39 artifact.
- `git diff --check` passed.
- Tests were not run. Native TEST activation, generated Nexo-pack contents, client appearance, and in-game arrival across stacked/disjoint stall volumes remain unverified.
- Interactive locator preview: https://enthusia-stall-locator-preview.awareyak.chatgpt.site (mobile-responsive simulation; ChatGPT sign-in required; not native-client acceptance).
