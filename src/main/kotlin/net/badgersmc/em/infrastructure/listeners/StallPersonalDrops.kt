package net.badgersmc.em.infrastructure.listeners

import net.badgersmc.em.application.StallAccessSettingsService
import net.badgersmc.em.domain.stall.Stall
import net.badgersmc.em.domain.stall.StallAccessSettings
import net.badgersmc.em.domain.stall.StallCapability
import org.bukkit.entity.Item
import org.bukkit.entity.Player
import java.util.UUID
import java.util.WeakHashMap

/** Server-thread only. Never persist a claim on a stack, trust its thrower or retain unloaded entities. */
internal class StallPersonalDrops(private val regions: StallAccessRegions, private val access: StallAccessSettingsService) {
    private data class Claim(
        val actor: UUID,
        val world: String,
        val region: String,
        val stallId: String,
        val ownership: String,
        val moderationRevision: Long,
    )

    private val claims = WeakHashMap<Item, Claim>()

    private fun claim(actor: UUID, stall: Stall) = Claim(
        actor, stall.world, stall.regionId, stall.id.value, StallAccessSettings.ownershipKey(stall), stall.moderationRevision,
    )

    fun record(player: Player, item: Item, stall: Stall) {
        val actor = player.uniqueId
        if (!eligible(player, stall) || access.allows(stall.id.value, actor, StallCapability.ITEM_PICKUP)) return
        claims[item] = claim(actor, stall)
    }

    fun mayReclaim(player: Player, item: Item, stall: Stall?): Boolean {
        val recorded = claims[item] ?: return false
        return stall != null && recorded == claim(player.uniqueId, stall) && eligible(player, stall)
    }

    private fun eligible(player: Player, stall: Stall): Boolean =
        access.mayReclaimPersonalDrop(stall, player.uniqueId) && regions.at(player.location).singleOrNull() == stall

    fun mustSeparate(source: Item, target: Item): Boolean =
        claims.isNotEmpty() && currentClaim(source) != currentClaim(target)

    private fun currentClaim(item: Item): Claim? {
        val recorded = claims[item] ?: return null
        val stall = regions.at(item.location).singleOrNull()
        if (stall != null && recorded == claim(recorded.actor, stall) &&
            access.mayReclaimPersonalDrop(stall, recorded.actor)) return recorded
        claims.remove(item)
        return null
    }

    fun forgetMixed(source: Item, target: Item) {
        if (claims.isNotEmpty() && claims[source] != claims[target]) {
            claims.remove(source)
            claims.remove(target)
        }
    }
}
