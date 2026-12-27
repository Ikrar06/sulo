package dev.ikrar.sulo.core.neosia

import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/**
 * Every key of NEOSIA's data starts with this. The app keeps them in an encrypted store of their own, one per SIKOLA
 * account, behind the same [KeyValueStore] it gives the core.
 */
public const val NEOSIA_DATA_PREFIX: String = "neosia:"
private const val SNAPSHOT_PREFIX = "${NEOSIA_DATA_PREFIX}snap:"

internal fun snapshotKey(endpoint: NeosiaEndpoint): String = SNAPSHOT_PREFIX + endpoint.id

/** The last known answer of one endpoint, projected. */
@Serializable
internal data class NeosiaSnapshot(
    val endpoint: String,
    val v: Long,
    /** Stays when NEOSIA later answers in a shape Sulo does not know. */
    val data: JsonElement?,
    val changedAt: Long,
    val seenAt: Long,
    /** Set while the latest answer had an unknown shape. */
    val unknownShapeAt: Long?,
) {
    val fields: JsonObject? get() = data as? JsonObject
    val hasData: Boolean get() = data != null && data !is JsonNull
}

/** What NEOSIA told so far. Whatever is missing is simply not known; nothing is guessed. */
public class NeosiaData internal constructor(internal val snapshots: Map<NeosiaEndpoint, NeosiaSnapshot>) {
    /** Nothing was ever captured. */
    public val isEmpty: Boolean get() = snapshots.isEmpty()
    public val lastSeenAt: Long? get() = snapshots.values.maxOfOrNull { it.seenAt }

    /** NEOSIA changed: what is shown may be incomplete. */
    public val changedShape: Set<NeosiaEndpoint> get() = snapshots.filterValues { it.unknownShapeAt != null }.keys

    internal operator fun get(endpoint: NeosiaEndpoint): JsonObject? = snapshots[endpoint]?.fields

    public companion object {
        public val EMPTY: NeosiaData = NeosiaData(emptyMap())
    }
}

private val GPA_FIELDS = setOf("ipk", "ips", "ip", "indeks_prestasi_semester", "indeks_prestasi_kumulatif")

internal fun withoutGpa(value: JsonElement): JsonElement = when (value) {
    is JsonArray -> JsonArray(value.map(::withoutGpa))
    is JsonObject -> JsonObject(value.filterKeys { it.lowercase() !in GPA_FIELDS }.mapValues { withoutGpa(it.value) })
    else -> value
}

/** For every screen: that grades were captured is known, the grades and the GPA themselves are not. */
public suspend fun readNeosia(store: KeyValueStore): NeosiaData = NeosiaData(
    readNeosiaWithGrades(store).snapshots.mapValues { (endpoint, snapshot) ->
        val shown = if (endpoint.hasGrades && snapshot.hasData) JsonObject(emptyMap()) else snapshot.data?.let(::withoutGpa)
        snapshot.copy(data = shown)
    },
)

/** Only while a screen shows grades. */
public suspend fun readNeosiaWithGrades(store: KeyValueStore): NeosiaData {
    val found = NeosiaEndpoint.entries.mapNotNull { endpoint ->
        store.readJson<NeosiaSnapshot>(snapshotKey(endpoint))?.takeIf { it.v == CAPTURE_VERSION }?.let { endpoint to it }
    }
    return NeosiaData(found.toMap())
}

/** Deletes what was kept of answers Sulo no longer reads. */
public suspend fun pruneNeosia(store: KeyValueStore) {
    val listed = NeosiaEndpoint.entries.map(::snapshotKey).toSet()
    val stale = store.keys(SNAPSHOT_PREFIX).filter { it !in listed }
    if (stale.isNotEmpty()) store.remove(stale)
}
