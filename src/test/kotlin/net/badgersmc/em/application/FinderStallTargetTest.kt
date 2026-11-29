package net.badgersmc.em.application

import net.badgersmc.em.domain.ports.RegionProvider.Footprint
import net.badgersmc.em.domain.ports.RegionProvider.Vertex
import net.badgersmc.em.domain.ports.RegionProvider.Volume
import kotlin.test.Test
import kotlin.test.assertEquals

class FinderStallTargetTest {
    @Test fun `vertical approach retains the horizontal position inside a stall piece`() {
        val vertices = listOf(Vertex(0.0, 0.0), Vertex(10.0, 0.0), Vertex(10.0, 10.0), Vertex(0.0, 10.0))
        val shape = Footprint(vertices, 4.0, 8.0, listOf(Volume(vertices, 4.0, 8.0)))
        assertEquals(FinderTrailTracker.Point(3.0, 4.0, 6.0), FinderStallTarget.nearest(shape, 3.0, 0.0, 6.0))
        assertEquals(FinderTrailTracker.Point(3.0, Math.nextDown(8.0), 6.0),
            FinderStallTarget.nearest(shape, 3.0, 12.0, 6.0))
    }
}
