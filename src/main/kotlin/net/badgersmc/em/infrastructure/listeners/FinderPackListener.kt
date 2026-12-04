package net.badgersmc.em.infrastructure.listeners

import com.github.retrooper.packetevents.event.PacketListenerAbstract
import com.github.retrooper.packetevents.event.PacketListenerPriority
import com.github.retrooper.packetevents.event.PacketReceiveEvent
import com.github.retrooper.packetevents.event.PacketSendEvent
import com.github.retrooper.packetevents.event.UserDisconnectEvent
import com.github.retrooper.packetevents.protocol.packettype.PacketType
import com.github.retrooper.packetevents.wrapper.configuration.client.WrapperConfigClientResourcePackStatus
import com.github.retrooper.packetevents.wrapper.configuration.server.WrapperConfigServerResourcePackRemove
import com.github.retrooper.packetevents.wrapper.configuration.server.WrapperConfigServerResourcePackSend
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientResourcePackStatus
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerResourcePackRemove
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerResourcePackSend
import java.util.UUID

/** Observe even cancelled client statuses: pack managers may consume them before Bukkit sees them. */
internal class FinderPackListener(
    val state: FinderPackState = FinderPackState(),
    private val readStatus: (PacketReceiveEvent) -> Pair<UUID?, String> = ::readPackStatus,
) :
    PacketListenerAbstract(PacketListenerPriority.MONITOR) {
    override fun onPacketSend(event: PacketSendEvent) {
        if (event.isCancelled) return
        val player = event.user.uuid ?: return
        try {
            when (event.packetType) {
                PacketType.Play.Server.RESOURCE_PACK_SEND ->
                    WrapperPlayServerResourcePackSend(event).packId?.let { state.request(player, it) }
                PacketType.Configuration.Server.RESOURCE_PACK_SEND ->
                    WrapperConfigServerResourcePackSend(event).packId?.let { state.request(player, it) }
                PacketType.Play.Server.RESOURCE_PACK_REMOVE ->
                    state.remove(player, WrapperPlayServerResourcePackRemove(event).packId)
                PacketType.Configuration.Server.RESOURCE_PACK_REMOVE ->
                    state.remove(player, WrapperConfigServerResourcePackRemove(event).packId)
            }
        } catch (_: RuntimeException) {
            // Never interfere with another plugin's pack traffic or allow an unreadable request.
            state.remove(player, null)
        }
    }

    override fun onPacketReceive(event: PacketReceiveEvent) {
        val player = event.user.uuid ?: return
        try {
            if (event.packetType == PacketType.Play.Client.RESOURCE_PACK_STATUS ||
                event.packetType == PacketType.Configuration.Client.RESOURCE_PACK_STATUS) {
                val (id, status) = readStatus(event)
                id?.let { state.result(player, it, status) }
            }
        } catch (_: RuntimeException) {
            state.remove(player, null)
        }
    }

    override fun onUserDisconnect(event: UserDisconnectEvent) {
        event.user.uuid?.let(state::forget)
    }
}

private fun readPackStatus(event: PacketReceiveEvent): Pair<UUID?, String> =
    if (event.packetType == PacketType.Configuration.Client.RESOURCE_PACK_STATUS) {
        val packet = WrapperConfigClientResourcePackStatus(event)
        packet.packId to packet.result.name
    } else {
        val packet = WrapperPlayClientResourcePackStatus(event)
        packet.packId to packet.result.name
    }
