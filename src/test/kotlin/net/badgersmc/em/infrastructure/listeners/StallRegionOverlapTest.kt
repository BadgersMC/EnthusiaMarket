package net.badgersmc.em.infrastructure.listeners

import com.sk89q.worldedit.math.BlockVector3
import com.sk89q.worldedit.math.BlockVector2
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion
import com.sk89q.worldguard.protection.regions.ProtectedPolygonalRegion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StallRegionOverlapTest {
    private val existingPiece = ProtectedCuboidRegion(
        "stall4__air_0000", BlockVector3.at(0, 1, 0), BlockVector3.at(1, 3, 1),
    )
    private val candidate = StallRegionBox(1, 2, 1, 2, 2, 1)

    @Test fun `rejects intersecting blocks inside another stall air piece`() {
        assertTrue(StallRegionOverlap.overlaps("stall5", "stall", "market", listOf(candidate), listOf(existingPiece)))
    }

    @Test fun `ignores a logical root marker when its air pieces define the interior`() {
        val root = ProtectedCuboidRegion("stall4", BlockVector3.at(1, 2, 1), BlockVector3.at(1, 2, 1))
        val awayPiece = ProtectedCuboidRegion(
            "stall4__air_0000", BlockVector3.at(10, 1, 10), BlockVector3.at(11, 3, 11),
        )
        assertFalse(StallRegionOverlap.overlaps("stall5", "stall", "market", listOf(candidate), listOf(root, awayPiece)))
    }

    @Test fun `allows adjacent interiors that do not share a block`() {
        val adjacent = StallRegionBox(2, 1, 0, 3, 3, 1)
        assertFalse(StallRegionOverlap.overlaps("stall5", "stall", "market", listOf(adjacent), listOf(existingPiece)))
    }

    @Test fun `rejects a lower stall volume that reaches into a stacked stall`() {
        val upper = ProtectedCuboidRegion(
            "stall30__air_0000", BlockVector3.at(0, 100, 0), BlockVector3.at(4, 120, 4),
        )
        val lowerInterior = StallRegionBox(0, 10, 0, 4, 110, 4)

        assertTrue(StallRegionOverlap.overlaps("stall29", "stall", "market", listOf(lowerInterior), listOf(upper)))
    }

    @Test fun `audits vertically stacked stalls as non-overlapping when interiors do not share blocks`() {
        val lower = ProtectedCuboidRegion(
            "stall29__air_0000", BlockVector3.at(0, 10, 0), BlockVector3.at(4, 99, 4),
        )
        val upper = ProtectedCuboidRegion(
            "stall30__air_0000", BlockVector3.at(0, 100, 0), BlockVector3.at(4, 120, 4),
        )

        assertEquals(emptyList(), StallRegionOverlap.audit("stall", "market", listOf(lower, upper)).overlaps)
    }

    @Test fun `audits and names existing stalls whose interiors overlap`() {
        val lower = ProtectedCuboidRegion(
            "stall29__air_0000", BlockVector3.at(0, 10, 0), BlockVector3.at(4, 110, 4),
        )
        val upper = ProtectedCuboidRegion(
            "stall30__air_0000", BlockVector3.at(0, 100, 0), BlockVector3.at(4, 120, 4),
        )

        assertEquals(listOf("stall29" to "stall30"), StallRegionOverlap.audit("stall", "market", listOf(lower, upper)).overlaps)
    }

    @Test fun `marks oversized legacy polygons unverified instead of reporting a clean audit`() {
        val legacy = ProtectedPolygonalRegion(
            "stall29",
            listOf(BlockVector2.at(0, 0), BlockVector2.at(2_000, 0), BlockVector2.at(2_000, 2_000), BlockVector2.at(0, 2_000)),
            0,
            100,
        )
        val upper = ProtectedCuboidRegion(
            "stall30", BlockVector3.at(0, 1, 0), BlockVector3.at(2_000, 100, 2_000),
        )

        val report = StallRegionOverlap.audit("stall", "market", listOf(legacy, upper))
        assertEquals(emptyList(), report.overlaps)
        assertEquals(listOf("stall29" to "stall30"), report.unverified)
    }
}
