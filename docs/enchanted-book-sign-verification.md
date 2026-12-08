# Enchanted-book shop sign verification

When Market renders a shop sign for an enchanted book with stored enchantments, the item line shall show a stored enchantment name and its level. A level-I enchantment with a maximum level of one shall show its name alone. If the book has multiple stored enchantments, Market shall select the first by registry key and append `+N` for the number of additional enchantments. The level and count shall remain readable when a long name needs to be shortened.

When an existing shop sign is refreshed, Market shall derive the label from the listing’s serialized item. A stock change is not required for the first refresh after startup. The existing quantity, price, stock, and shop direction remain part of the sign.

The refresh regression first failed on the unchanged renderer, which wrote the generic enchanted-book label for both saved listings. After the change, all 66 focused tests passed against the pinned LumaGuilds 3.0.39 JAR. Coverage includes a serialized book on the timer path, a listing edit with unchanged stock, width and suffix handling, and existing format and search behavior. Local Gradle needed an external Gson classpath-ordering init script. No project-local EARS validator was present.

The mobile simulation exercises the old and refreshed sign for four example books. In-game Java and Bedrock layout verification is pending.

## BadgersMC port

All 48 focused tests passed on the BadgersMC search branch with the sign changes applied. The port preserves upstream sign colors and the existing display-name and material truncation for other shop items. The width-based enchanted-book formatter applies only to enchantment labels.
