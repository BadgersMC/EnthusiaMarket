package net.badgersmc.em.websync

import com.google.gson.reflect.TypeToken

data class CanonicalStall(val id: String, val buildingId: String, val floor: Int)
data class CanonicalProvenance(
    val mapperCommit: String,
    val sourceSha256: String,
    val approvedPolygonFingerprint: String,
    val recordCount: Int,
)

class CanonicalMarketMap private constructor(
    val stalls: Map<String, CanonicalStall>,
    val provenance: CanonicalProvenance,
) {
    /** Stable-sorted canonical stall identifiers (stall1 through stall50). */
    val stallIds: List<String> = stalls.keys.sortedBy { it.removePrefix("stall").toInt() }
    val stallCount: Int get() = stalls.size

    fun validate(): List<String> {
        val expected = (1..WINTER_STALL_COUNT).map { "stall$it" }.toSet()
        val errors = mutableListOf<String>()
        if (stalls.keys != expected) errors += "canonical_ids"
        if (stallCount != WINTER_STALL_COUNT || provenance.recordCount != WINTER_STALL_COUNT) errors += "canonical_count"
        if (provenance.mapperCommit != MAPPER_COMMIT || provenance.sourceSha256 != SOURCE_SHA256 ||
            provenance.approvedPolygonFingerprint != POLYGON_FINGERPRINT
        ) errors += "canonical_provenance"
        if (stalls.values.any { !it.buildingId.matches(Regex("building-[1-9][0-9]*")) || it.floor !in -64..1024 }) {
            errors += "canonical_values"
        }
        return errors
    }

    companion object {
        const val WINTER_STALL_COUNT = 50
        const val MAPPER_COMMIT = "62cf57e1d50b52482c4635e799f0153c0141483e"
        const val SOURCE_SHA256 = "3fc22c55fcfc502ce069b0d105bcaaa0745faa7eb0d1d58a7d5c3da0baaf3bc0"
        const val POLYGON_FINGERPRINT = "6e616f95109895fc65fd882b9d9e3b9383080eab517978496db48b2d6a80e4c8"

        fun load(classLoader: ClassLoader = CanonicalMarketMap::class.java.classLoader): CanonicalMarketMap {
            val stallsJson = classLoader.getResourceAsStream("market/canonical-market-stalls.json")
                ?.bufferedReader()?.use { it.readText() } ?: error("Canonical stall map is missing")
            val provenanceJson = classLoader.getResourceAsStream("market/canonical-market-stalls.provenance.json")
                ?.bufferedReader()?.use { it.readText() } ?: error("Canonical provenance is missing")
            val type = object : TypeToken<List<CanonicalStall>>() {}.type
            val list: List<CanonicalStall> = com.google.gson.Gson().fromJson(stallsJson, type)
            val provenance = WebsiteSyncJson.parse(provenanceJson, CanonicalProvenance::class.java)
            return CanonicalMarketMap(list.associateBy { it.id }, provenance)
        }

        fun unavailable(): CanonicalMarketMap = CanonicalMarketMap(
            emptyMap(), CanonicalProvenance("", "", "", 0)
        )
    }
}
