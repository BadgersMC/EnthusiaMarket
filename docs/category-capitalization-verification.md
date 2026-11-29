# Capitalized search categories - REQ-423

Base: fork main 82ce9cb, inspected/fetched before isolated work. Only the shared MaterialSuggestions display vocabulary changes: Stone, Storage, Shulker, Ore_Blocks and all other categories use initial capitals. Canonical keys and enum material names are unchanged. Explicit category selectors use the same labels.

Regression evidence: 11 query/completion cases executed against the prior implementation with 3 assertion failures. After implementation, targeted MaterialSuggestionsTest, MarketSearchQueryTest and MarketSearchCommandRegistrationTest passed: {'tests': 13, 'failures': 0, 'errors': 0, 'skipped': 0}. This includes parsing every capitalized category and actual Brigadier command registration. git diff --check passed. No full suite, hosted checks or native-client acceptance is claimed by this local record. Project-local EARS/state helpers are absent.

Interactive simulation: previews/search-category-capitalization.html. It is a responsive command-suggestion preview, not native Minecraft rendering.

Source review: stdlib-only formatting remains in application, filter still ignores case, category parsing still normalizes with Locale.ROOT, underscores preserve single-argument completion. Deployment is pending.
