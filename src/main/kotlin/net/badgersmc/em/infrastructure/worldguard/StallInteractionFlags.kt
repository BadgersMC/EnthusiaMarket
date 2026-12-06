package net.badgersmc.em.infrastructure.worldguard

import com.sk89q.worldguard.protection.flags.Flags
import com.sk89q.worldguard.protection.flags.RegionGroup
import com.sk89q.worldguard.protection.flags.StateFlag
import com.sk89q.worldguard.protection.regions.ProtectedRegion

/** Explicit overrides for the parent market's anvil and interaction denials. */
internal fun applyStallInteractionDefaults(region: ProtectedRegion, floor: Boolean) {
    // Market's anvil capability still governs access inside the stall interior.
    region.allowIfUnset(Flags.USE_ANVIL, if (floor) RegionGroup.MEMBERS else RegionGroup.ALL)
    if (floor) region.allowIfUnset(Flags.INTERACT, RegionGroup.MEMBERS)
}

private fun ProtectedRegion.allowIfUnset(flag: StateFlag, group: RegionGroup) {
    if (getFlag(flag) != null) return
    setFlag(flag, StateFlag.State.ALLOW)
    setFlag(flag.regionGroupFlag, group)
}
