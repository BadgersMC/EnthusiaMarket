package net.badgersmc.em.websync

import java.util.UUID

/** Owned by the tick thread. Only the immutable batch of misses crosses to the sync worker. */
internal class WebsiteNames(
    private val online: (UUID) -> String?,
    private val offline: (UUID) -> String?,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private data class Entry(val name: String?, val expires: Long)
    private val entries = object : LinkedHashMap<UUID, Entry>(512, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<UUID, WebsiteNames.Entry>) = size > 8192
    }
    private var pending = false

    fun remember(id: UUID, name: String?) {
        entries[id] = Entry(name, clock() + if (name == null) 60_000L else 3_600_000L)
    }

    fun peek(id: UUID): String? = entries[id]?.name

    fun ready(ids: Set<UUID>, submit: (() -> Unit) -> Boolean, main: (() -> Unit) -> Unit): Boolean {
        if (pending) return false
        val now = clock()
        val missing = ids.filter { id ->
            online(id)?.let { remember(id, it) }
            (entries[id]?.expires ?: Long.MIN_VALUE) <= now
        }
        if (missing.isEmpty()) return true
        pending = true
        val accepted = submit {
            val results = missing.associateWith { runCatching { offline(it) }.getOrNull() }
            main {
                results.forEach { (id, name) ->
                    // A join/rename while the offline read was running takes precedence.
                    if ((entries[id]?.expires ?: Long.MIN_VALUE) <= now) remember(id, name)
                }
                pending = false
            }
        }
        if (!accepted) pending = false
        return false
    }
}

internal fun websiteNames() = WebsiteNames({ org.bukkit.Bukkit.getPlayer(it)?.name }, { id ->
    check(!org.bukkit.Bukkit.isPrimaryThread())
    org.bukkit.Bukkit.getOfflinePlayer(id).name
})
