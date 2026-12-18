package net.badgersmc.em.websync

import kotlin.test.Test
import kotlin.test.assertFalse
import java.io.File

class WebsiteNamesTest {
    @Test
    fun tickProjectionNeverReadsOfflineFiles() {
        for (name in listOf("PublicSnapshotProjector", "PublicOwnerProjection")) {
            val code = File("src/main/kotlin/net/badgersmc/em/websync/$name.kt").readText()
            assertFalse(code.contains("getOfflinePlayer("), "$name performs offline I/O on the tick thread")
        }
    }

    @Test
    fun waitsForWorkerAndPreservesNewerJoinName() {
        val id = java.util.UUID.randomUUID()
        val other = java.util.UUID.randomUUID()
        val names = WebsiteNames({ null }, { if (it == other) "Other" else "Old" })
        var queued: (() -> Unit)? = null
        val submit: (() -> Unit) -> Boolean = { queued = it; true }
        val ids = setOf(id, other)
        assertFalse(names.ready(ids, { false }) { it() })
        assertFalse(names.ready(ids, submit) { it() })
        assertFalse(names.ready(ids, { error("duplicate submission") }) { it() })
        names.remember(id, "New")
        queued!!()
        kotlin.test.assertTrue(names.ready(ids, { error("cache miss") }) { it() })
        kotlin.test.assertEquals("New", names.peek(id))
        kotlin.test.assertEquals("Other", names.peek(other))
    }

    @Test
    fun negativeResultsAreCachedBriefly() {
        var time = 1L
        val names = WebsiteNames({ null }, { null }, { time })
        val ids = setOf(java.util.UUID.randomUUID())
        fun ready() = names.ready(ids, { it(); true }) { it() }
        assertFalse(ready())
        kotlin.test.assertTrue(ready())
        time += 60_001
        assertFalse(ready())
    }
}
