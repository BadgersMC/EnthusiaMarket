# Stall workstation and axe interactions

WHEN a stall owner or region member uses an anvil or strips a log in the stall, Market SHALL supply the required WorldGuard interaction flags on the applicable stall region. The existing stall access policy continues to govern anvil use in the interior. Floor-layer anvil and interaction permissions are scoped to region members.

On PROD v1.0.84 and WorldGuard 7.0.21, both market and warzone set use-anvil and interact to deny. The inspected stall 4 interior had no use-anvil override, and its floor regions had no interact override. WorldGuard checks use-anvil separately and treats an axe transformation as interaction plus block placement.

New regions receive the flags when created. Existing regions receive missing defaults during Market's normal ownership reconciliation. Explicit region flag overrides are preserved. No geometry, entrance boundary, floor break rule or parent-region flag is edited.

Local focused tests cover newly created regions, existing region defaults, explicit overrides and the single-block grouped root. Native verification is pending. Use a non-operator owner in a controlled stall to open an anvil and strip a log, then verify a visitor cannot strip the same log or use an anvil forbidden by Market access.

## Floor-level chest access

WHEN a floor region has no explicit chest-access flag, Market SHALL grant chest access to stall members while creating the floor or resyncing ownership. The existing inventory access checks still apply. PROD region readback found the parent Market chest-access denial and 84 floor regions without a chest-access override. The ownership-resync regression checks the members-only default and preservation of an explicit denial. To verify in game, place a chest in the editable floor of an occupied stall, open it as the owner, and check a visitor cannot open it. Native verification and rollout remain separate.
