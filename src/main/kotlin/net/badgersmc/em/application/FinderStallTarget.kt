package net.badgersmc.em.application

import net.badgersmc.em.domain.ports.RegionProvider

/** Chooses a point on or inside a stall volume, rather than steering every player to one corner. */
object FinderStallTarget {
    fun nearest(shape: RegionProvider.Footprint, x: Double, y: Double, z: Double): FinderTrailTracker.Point? {
        val volumes = shape.volumes.ifEmpty { listOf(RegionProvider.Volume(shape.vertices, shape.minY, shape.maxY)) }
        return volumes.asSequence().filter { it.vertices.size >= 3 && it.minY < it.maxY }
            .map { volume ->
                val targetY = y.coerceIn(volume.minY, Math.nextDown(volume.maxY))
                val (targetX, targetZ) = if (volume.containsHorizontal(x, z)) x to z else nearestHorizontal(volume.vertices, x, z)
                FinderTrailTracker.Point(targetX, targetY, targetZ)
            }
            .minByOrNull { it.distance(FinderTrailTracker.Point(x, y, z)) }
    }

    private fun nearestHorizontal(vertices: List<RegionProvider.Vertex>, x: Double, z: Double): Pair<Double, Double> {
        var bestX = vertices.first().x
        var bestZ = vertices.first().z
        var bestDistance = Double.POSITIVE_INFINITY
        vertices.indices.forEach { index ->
            val a = vertices[index]
            val b = vertices[(index + 1) % vertices.size]
            val dx = b.x - a.x
            val dz = b.z - a.z
            val lengthSquared = dx * dx + dz * dz
            val ratio = if (lengthSquared == 0.0) 0.0 else (((x - a.x) * dx + (z - a.z) * dz) / lengthSquared).coerceIn(0.0, 1.0)
            val candidateX = a.x + ratio * dx
            val candidateZ = a.z + ratio * dz
            val distance = (candidateX - x) * (candidateX - x) + (candidateZ - z) * (candidateZ - z)
            if (distance < bestDistance) {
                bestX = candidateX
                bestZ = candidateZ
                bestDistance = distance
            }
        }
        return bestX to bestZ
    }
}
