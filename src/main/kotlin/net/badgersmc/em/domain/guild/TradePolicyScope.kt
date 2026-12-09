package net.badgersmc.em.domain.guild

import net.badgersmc.em.domain.stall.OwnerType
import net.badgersmc.em.domain.stall.Stall
import net.badgersmc.em.domain.stall.StallState

internal const val PERSONAL_POLICY_PREFIX = "stall:"

internal fun Stall.tradePolicyScope(): String? = when (owner.type) {
    OwnerType.GUILD -> owner.id
    OwnerType.SOLO -> if (state == StallState.OWNED || state == StallState.GRACE) {
        "$PERSONAL_POLICY_PREFIX${id.value}:${owner.id}"
    } else null
    OwnerType.NONE -> null
}
