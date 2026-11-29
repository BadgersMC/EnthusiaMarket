package net.badgersmc.em.infrastructure.listeners

import java.util.UUID
import kotlin.test.*

class FinderPackStateTest {
    private val state = FinderPackState()
    private val player = UUID.randomUUID()
    private val pack = UUID.randomUUID()

    @Test fun `success survives unrelated decline and pending statuses`() {
        state.request(player, pack)
        state.result(player, pack, "ACCEPTED")
        assertEquals(false, state.loaded(player))
        state.result(player, pack, "SUCCESSFULLY_LOADED")
        val other = UUID.randomUUID()
        state.request(player, other)
        state.result(player, other, "DECLINED")
        assertEquals(true, state.loaded(player))
    }

    @Test fun `failure replacement and removal revoke availability`() {
        for (failure in listOf("DECLINED", "FAILED_DOWNLOAD", "INVALID_URL", "FAILED_RELOAD", "DISCARDED")) {
            state.request(player, pack)
            state.result(player, pack, "SUCCESSFULLY_LOADED")
            state.result(player, pack, failure)
            assertEquals(false, state.loaded(player), failure)
        }
        state.request(player, pack)
        state.result(player, pack, "SUCCESSFULLY_LOADED")
        state.request(player, pack)
        assertEquals(false, state.loaded(player))
        state.result(player, pack, "SUCCESSFULLY_LOADED")
        state.remove(player, pack)
        assertEquals(false, state.loaded(player))
    }

    @Test fun `unsolicited status cannot grant availability and players stay isolated`() {
        state.result(player, pack, "SUCCESSFULLY_LOADED")
        assertNull(state.loaded(player))
        state.request(player, pack)
        state.result(UUID.randomUUID(), pack, "SUCCESSFULLY_LOADED")
        assertEquals(false, state.loaded(player))
    }

    @Test fun `remove all rejects late result and disconnect clears session`() {
        state.request(player, pack)
        state.remove(player, null)
        state.result(player, pack, "SUCCESSFULLY_LOADED")
        assertEquals(false, state.loaded(player))
        state.forget(player)
        assertNull(state.loaded(player))
        state.request(player, pack)
        state.clear()
        assertNull(state.loaded(player))
    }
}
