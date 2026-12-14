package net.badgersmc.em.application

import net.badgersmc.em.domain.ports.GuildProvider
import net.badgersmc.em.domain.ports.MarketMutationGate
import net.badgersmc.em.domain.ports.StallAccessPolicy
import net.badgersmc.em.domain.stall.*
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

internal class StallManagerBlacklistException : IllegalStateException("An authorized stall manager cannot be blacklisted")

/** Server-thread policy decisions; cached persistence/ownership observations are thread-safe. */
class StallAccessSettingsService(
    private val index: StallAccessIndex,
    private val repository: StallAccessSettingsRepository,
    private val guilds: GuildProvider,
    private val gate: MarketMutationGate,
) : StallAccessPolicy {
    private val settings = ConcurrentHashMap<String, StallAccessSettings>()
    private val uncertain = ConcurrentHashMap.newKeySet<String>()
    init {
        repository.all().forEach { settings[it.stallId] = it }
        index.onCommittedStall { stall ->
            if (stall.state != StallState.MODERATION_HOLD) {
                settings.computeIfPresent(stall.id.value) { _, policy ->
                    policy.takeIf { stall.state in ACTIVE_STATES && it.ownershipKey == StallAccessSettings.ownershipKey(stall) }
                }
            }
        }
    }

    fun current(stall: Stall): StallAccessSettings = settings[stall.id.value]
        ?.takeIf { stall.state in ACTIVE_STATES && it.ownershipKey == StallAccessSettings.ownershipKey(stall) }
        ?: StallAccessSettings.defaults(stall)

    fun mayManage(stall: Stall, actor: UUID): Boolean = stall.id.value !in uncertain &&
        index.isFresh(stall.id.value) && !gate.isStallLocked(stall.id.value) &&
        stall.state in ACTIVE_STATES && ownerAllowsManagement(stall, actor)

    private fun ownerAllowsManagement(stall: Stall, actor: UUID): Boolean = when (stall.owner.type) {
        OwnerType.NONE -> false
        OwnerType.SOLO -> soloMember(stall, actor)
        OwnerType.GUILD -> guildManager(stall, actor)
    }

    private fun guildManager(stall: Stall, actor: UUID): Boolean =
        guilds.isMember(actor, stall.owner.id) &&
            guilds.hasShopPermission(actor, stall.owner.id, GuildProvider.GuildPermission.MANAGE_SHOPS)

    fun edit(actor: UUID, id: String, change: (StallAccessSettings) -> StallAccessSettings): StallAccessSettings {
        val stall = index.cached(id) ?: error("Stall missing")
        check(mayManage(stall, actor)) { "Not authorized or stall reserved" }
        val previous = current(stall)
        val next = change(previous)
        check(next.stallId == previous.stallId && next.ownershipKey == previous.ownershipKey && next.revision == previous.revision)
        if (next.blacklist.any { mayManage(stall, it) }) throw StallManagerBlacklistException()
        check(next.allies.isEmpty() || stall.owner.type == OwnerType.GUILD) { "Allied access requires a guild stall" }
        next.allies.filter { (ally, grants) -> grants != previous.allies[ally] }.keys.forEach { ally ->
            check(guilds.areAllied(stall.owner.id, ally)) { "Guild is not currently allied" }
        }
        return try {
            repository.save(next, stall).also { settings[id] = it }
        } catch (failure: Exception) {
            uncertain.add(id)
            index.invalidate(id)
            runCatching { refreshIfUncertain(id) }
            throw failure
        }
    }

    /** Decorations require real stall membership. An allied stock grant is not a build grant. */
    fun mayPlaceStand(stall: Stall, actor: UUID): Boolean {
        val id = stall.id.value
        if (stall.state !in ACTIVE_STATES || id in uncertain || index.cached(id) != stall) return false
        // memberAllows checks index freshness and the moderation lock even for a matching snapshot.
        return actor !in current(stall).blacklist && memberAllows(stall, actor, StallCapability.STOCK)
    }

    fun mayReleaseMobBucket(stall: Stall, actor: UUID): Boolean {
        val id = stall.id.value
        if (stall.state !in ACTIVE_STATES || id in uncertain || !index.isFresh(id) || gate.isStallLocked(id)) return false
        val policy = current(stall)
        if (!policy.allowMobBuckets || actor in policy.blacklist) return false
        return when (stall.owner.type) {
            OwnerType.SOLO -> stall.owner.id == actor.toString()
            OwnerType.GUILD -> guildMemberAllows(stall, actor, StallCapability.STOCK)
            OwnerType.NONE -> false
        }
    }

    private fun soloMember(stall: Stall, actor: UUID): Boolean = stall.owner.id == actor.toString() || actor in stall.members

    /** Command-only reconciliation after an uncertain commit; never invoked by event checks. */
    fun refreshIfUncertain(id: String) {
        if (id !in uncertain) return
        val policy = repository.all().firstOrNull { it.stallId == id }
        if (policy == null) settings.remove(id) else settings[id] = policy
        index.refresh(id)
        uncertain.remove(id)
    }

    override fun allows(stallId: String, actor: UUID, capability: StallCapability): Boolean {
        val stall = index.cached(stallId) ?: return false
        if (stallId in uncertain || !index.isFresh(stallId)) return false
        if (stall.state !in ACTIVE_STATES) return capability !in StallAccessSettings.PRIVILEGED
        return activeAllows(stall, actor, capability)
    }

    private fun activeAllows(stall: Stall, actor: UUID, capability: StallCapability): Boolean {
        val policy = current(stall)
        if (actor in policy.blacklist) return false
        return memberAllows(stall, actor, capability) || policy.visitorAllows(capability) ||
            alliedAllows(stall.id.value, actor, capability)
    }

    override fun blacklistDenies(stallId: String, actor: UUID): Boolean = index.cached(stallId)?.let {
        it.state in ACTIVE_STATES && actor in current(it).blacklist
    } ?: false

    fun hasConfirmedEntryBlacklist(stallId: String, actor: UUID): Boolean =
        stallId !in uncertain && index.isFresh(stallId) && blacklistDenies(stallId, actor)

    /** Only a visitor pickup restriction is eligible for the personal-drop exception. */
    fun mayReclaimPersonalDrop(stall: Stall, actor: UUID): Boolean {
        val id = stall.id.value
        if (stall.state !in ACTIVE_STATES || stall.owner.type == OwnerType.NONE || stall.ownerSince == null) return false
        if (index.cached(id) != stall || gate.isStallLocked(id)) return false
        return !current(stall).visitorAllows(StallCapability.ITEM_PICKUP) && allows(id, actor, StallCapability.ENTRY)
    }

    private fun memberAllows(stall: Stall, actor: UUID, capability: StallCapability): Boolean {
        if (!index.isFresh(stall.id.value) || gate.isStallLocked(stall.id.value)) return false
        return when (stall.owner.type) {
            OwnerType.SOLO -> soloMember(stall, actor)
            OwnerType.GUILD -> guildMemberAllows(stall, actor, capability)
            OwnerType.NONE -> false
        }
    }

    private fun guildMemberAllows(stall: Stall, actor: UUID, capability: StallCapability): Boolean {
        if (!guilds.isMember(actor, stall.owner.id)) return false
        val permission = permission(capability) ?: return true
        return guilds.hasShopPermission(actor, stall.owner.id, permission)
    }

    private fun permission(capability: StallCapability): GuildProvider.GuildPermission? = when (capability) {
            StallCapability.CHESTS -> GuildProvider.GuildPermission.ACCESS_SHOP_CHESTS
            StallCapability.STOCK -> GuildProvider.GuildPermission.EDIT_SHOP_STOCK
            StallCapability.PRICES -> GuildProvider.GuildPermission.MODIFY_SHOP_PRICES
            else -> null
        }

    override fun alliedAllows(stallId: String, actor: UUID, capability: StallCapability): Boolean {
        val stall = index.cached(stallId) ?: return false
        if (stall.owner.type != OwnerType.GUILD) return false
        if (stallId in uncertain || !index.isFresh(stallId) || gate.isStallLocked(stallId)) return false
        val policy = current(stall)
        if (actor in policy.blacklist) return false
        return policy.allies.any { (ally, capabilities) ->
            capability in capabilities && guilds.isMember(actor, ally) && guilds.areAllied(stall.owner.id, ally)
        }
    }

    companion object { private val ACTIVE_STATES = setOf(StallState.OWNED, StallState.GRACE) }
}
