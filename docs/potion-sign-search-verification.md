# Potion signs and item search

When a shop advertises a potion, Market shall show its potion name on the sign and preserve the level for a stronger potion. Existing signs shall update through stock refresh. When a player searches by potion name, Market shall find matching potion variants, including inside supported containers. An explicit level or bottle form shall restrict the results.

The report shows several splash potions advertised with the same generic name. The existing sign renderer uses the material name, and search only compares material names and stored book enchantments.

Paper 26.2 probe `20261209T203716Z-4b79ab0bfe` reproduced the generic splash sign and missing Strength II search result on the 1.0.98 release. The candidate probe `20261209T203750Z-bcf2fa9f0e` rendered Strength II and verified level, form, extended duration, searchable shulker contents and hidden shops. Potion filters use the existing bounded search traversal. The shared shop-sign renderer is used for creation, stock refresh and admin repaint. No project-local EARS or state helper was present. Native player acceptance remains pending.

## Music discs

When a shop advertises a vanilla music disc, Market shall render its track title within the existing sign width. The bare title and the explicit `disc:` selector shall find that disc in eligible shops, including supported containers. The selector shall distinguish the original Creator from Creator (Music Box), and accept the numbered disc 5. Legacy material searches still work.
