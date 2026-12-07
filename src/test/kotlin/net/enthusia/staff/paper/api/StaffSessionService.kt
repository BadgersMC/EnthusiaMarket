package net.enthusia.staff.paper.api

import java.util.UUID

/** Represents the optional EnthusiaStaff Bukkit service contract in Market tests. */
fun interface StaffSessionService {
    fun hasActiveSession(staffId: UUID): Boolean
}
