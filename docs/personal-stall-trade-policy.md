# Personal stall trade policies

WHEN the current owner of a personal stall runs /em guild policy, Market SHALL open controls for that stall's tariffs and embargoes. WHEN a player runs /em guild policy guild, Market SHALL apply the existing guild membership and MANAGE_SHOPS checks. IF ownership changes before a menu edit, Market SHALL reject the stale edit.

Personal rules are stored under the stall ID and owner UUID. A different owner, a different stall, and guild ownership each have their own scope. An owner who later reacquires the same stall can use their saved rules again. The stall owner is exempt from their own rule. Guild exemptions and the guild notification path retain their existing behavior. Affected visitors receive the configured stall-entry warning.

The policy is read from the resolved stall at quote and trade entry points. A SELL tariff increases the customer's cost. A BUY tariff reduces the payout. Barter quantities stay the same under a tariff. An embargo blocks all three directions for the selected guild.

Verify through the focused policy, trade and command tests. In a client, open the personal menu as a non-operator owner, create a tariff, and compare quotes at an affected stall and a different owner's stall. Change ownership while the menu is open and verify the stale save fails. Verify guild controls with an authorized manager and an ordinary member.

The interactive preview uses simulated shops and policies. No production activation is part of this change. The project-local EARS/state helpers were not found.
