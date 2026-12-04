package net.badgersmc.em.infrastructure.listeners

import com.github.retrooper.packetevents.event.PacketReceiveEvent
import com.github.retrooper.packetevents.event.UserDisconnectEvent
import com.github.retrooper.packetevents.protocol.packettype.PacketType
import io.mockk.*
import java.util.UUID
import kotlin.test.*

class FinderPackListenerTest {
    @Test fun `consumed statuses in configuration and play are observed without changing cancellation`() {
        for (phase in listOf(PacketType.Configuration.Client.RESOURCE_PACK_STATUS,
            PacketType.Play.Client.RESOURCE_PACK_STATUS)) {
            val player = UUID.randomUUID()
            val pack = UUID.randomUUID()
            val state = FinderPackState()
            state.request(player, pack)
            val listener = FinderPackListener(state) { pack to "SUCCESSFULLY_LOADED" }
            val event = mockk<PacketReceiveEvent>(relaxed = true)
            every { event.packetType } returns phase
            every { event.user.uuid } returns player
            every { event.isCancelled } returns true
            listener.onPacketReceive(event)
            assertEquals(true, state.loaded(player))
            verify(exactly = 0) { event.isCancelled = any() }
            val disconnect = mockk<UserDisconnectEvent>()
            every { disconnect.user.uuid } returns player
            listener.onUserDisconnect(disconnect)
            assertNull(state.loaded(player))
        }
    }
}
