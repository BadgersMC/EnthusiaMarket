package net.badgersmc.em.infrastructure.staff

import org.bukkit.entity.Player
import java.util.UUID

/** Consume the optional service from its provider to avoid a Market/Staff load dependency cycle. */
internal object StaffSessionAccess {
    private const val SERVICE = "net.enthusia.staff.paper.api.StaffSessionService"

    fun isActive(player: Player): Boolean {
        val server = player.server
        val staff = server.pluginManager.getPlugin("EnthusiaStaff")?.takeIf { it.isEnabled } ?: return false
        val registration = server.servicesManager.getRegistrations(staff)
            .firstOrNull { it.service.name == SERVICE } ?: return false
        return try {
            registration.service.getMethod("hasActiveSession", UUID::class.java)
                .invoke(registration.provider, player.uniqueId) == true
        } catch (_: ReflectiveOperationException) {
            false
        } catch (_: LinkageError) {
            false
        }
    }
}
