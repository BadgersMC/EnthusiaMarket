# Potion signs and item search

When a shop advertises a potion, Market shall show its potion name on the sign and preserve the level for a stronger potion. Existing signs shall update through stock refresh. When a player searches by potion name, Market shall find matching potion variants, including inside supported containers. An explicit level or bottle form shall restrict the results.

The report shows several splash potions advertised with the same generic name. The existing sign renderer uses the material name, and search only compares material names and stored book enchantments.

Paper 26.2 probe `20261209T203716Z-4b79ab0bfe` reproduced the generic splash sign and missing Strength II search result on the 1.0.98 release. The candidate probe `20261209T203750Z-bcf2fa9f0e` rendered Strength II and verified level, form, extended duration, searchable shulker contents and hidden shops. Potion filters use the existing bounded search traversal. The shared shop-sign renderer is used for creation, stock refresh and admin repaint. No project-local EARS or state helper was present. Native player acceptance remains pending.

## Music discs

When a shop advertises a vanilla music disc, Market shall render its track title within the existing sign width. The bare title and the explicit `disc:` selector shall find that disc in eligible shops, including supported containers. The selector shall distinguish the original Creator from Creator (Music Box), and accept the numbered disc 5. Legacy material searches still work.

## Follow-up on Market 1.0.100

When a potion has a custom display name, its sign shall use that name. Otherwise the sign shall show the effect name where the potion title and effect differ, such as Speed for Swiftness. An extended potion shall show Long in the header. If the quantity would cut the name short, the header shall carry the quantity. The existing renderer still limits signs to four lines and refreshes existing shops through the current stock refresh path.

Bare names, qualified potion names and disc titles shall be accepted by both search commands. Tab completion shall offer the same names. Automatic material matches and potion matches can coexist, including Water and bottled water. Explicit selectors still constrain item type, potion level, bottle form and duration. Searching a renamed potion by its effect still uses its original item metadata.

The 1.0.100 reports show shortened labels and missing search results. Those screenshots establish the display issue. The deployed logs did not show the corresponding search dispatch or its result.

Local Paper 26.3 probes compared the staged 1.0.100 artifact (20261210T015738Z-a804672b9b) with the candidate (20261210T015809Z-a3e597b2f7) using serialized shop item fixtures. The baseline reproduced the shortened Swiftness, Fire Resistance and Invisibility signs and did not accept the prefixed disc title. The candidate produced full names for the three cases, retained Strength II and preserved the custom name Runner. Both builds matched bare strength and pigstep through the shared matcher. The candidate also matched full potion and disc names and preserved hidden-shop exclusion. This proves metadata handling on an isolated server. The live search failure and actual client rendering remain unverified.

The stock-refresh regression exercises the saved potion template and the localized sell header together. Cleanup accepts the generated header with a quantity or Long marker, including a quantity from a previous shop edit. The renderer moves the quantity only when it fits on the header.

## Discs category

When a player searches for Discs or category:Discs, the search shall match complete music discs in searchable listings, including supported container contents. Tab completion shall offer Discs. Disc fragments, jukeboxes and hidden shops shall be excluded. Track titles and disc selectors retain their existing matching.

The two new category and completion tests failed on merged base 4a418dc. After adding the shared matcher, all 29 targeted tests passed with zero failures, errors or skips, and shadowJar built successfully. The existing preview demonstrates the category and individual track results. The project has no local EARS validator or SPEAR state helper.
