package net.badgersmc.em.infrastructure.worldguard

internal object StallRegionComponentId {
    const val AIR = "__air_"
    const val FLOOR = "__floor_"

    fun root(id: String): String = id.substringBefore(AIR).substringBefore(FLOOR)

    fun isFloor(id: String, root: String): Boolean = id.startsWith(root + FLOOR)

    fun isChild(id: String, root: String): Boolean =
        id.startsWith(root + AIR) || isFloor(id, root)
}
