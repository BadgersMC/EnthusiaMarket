package net.badgersmc.em.infrastructure.listeners

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Connection-local, bounded observations; no Bukkit access from network callbacks. */
internal class FinderPackState {
    private val players = ConcurrentHashMap<UUID, MutableMap<UUID, Boolean>>()

    fun request(player: UUID, pack: UUID) {
        players.compute(player) { _, previous ->
            val packs = previous ?: mutableMapOf()
            if (packs.size < MAX_PACKS || pack in packs) packs[pack] = false
            packs
        }
    }

    fun result(player: UUID, pack: UUID, status: String) {
        players.computeIfPresent(player) { _, packs ->
            if (pack in packs) {
                when (status) {
                    "SUCCESSFULLY_LOADED" -> packs[pack] = true
                    "DECLINED", "FAILED_DOWNLOAD", "INVALID_URL", "FAILED_RELOAD", "DISCARDED" -> packs.remove(pack)
                }
            }
            packs
        }
    }

    fun remove(player: UUID, pack: UUID?) {
        players.computeIfPresent(player) { _, packs ->
            if (pack == null) packs.clear() else packs.remove(pack)
            packs
        }
    }

    /** Null means no observed request: preserve Bukkit's startup/late-registration behavior. */
    fun loaded(player: UUID): Boolean? {
        var result: Boolean? = null
        players.computeIfPresent(player) { _, packs ->
            result = packs.values.any { it }
            packs
        }
        return result
    }

    fun forget(player: UUID) { players.remove(player) }
    fun clear() { players.clear() }

    private companion object { const val MAX_PACKS = 32 }
}
