package dev.ikrar.sulo.core.storage

import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.coreJson
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import kotlinx.serialization.KSerializer

public const val CURRENT_USER_KEY: String = "global:currentUser"

/** One kind of data kept per SIKOLA account, stored as `u:{id}:{name}`. */
public class UserKey<T> internal constructor(
    public val name: String,
    internal val serializer: KSerializer<T>,
    internal val default: T,
)

internal fun userKey(userId: Long, name: String): String = "u:$userId:$name"

public suspend fun currentUser(store: KeyValueStore): Long? = store.readJson<Long>(CURRENT_USER_KEY)

/**
 * What is stored, or the key's default. Text that no longer has the expected shape is copied aside first: the default
 * would otherwise be written over the user's own notes and added tasks.
 */
public suspend fun <T> readUser(store: KeyValueStore, userId: Long, key: UserKey<T>): T {
    val place = userKey(userId, key.name)
    val text = store.get(place) ?: return key.default
    if (text == "null") return key.default
    return try {
        coreJson.decodeFromString(key.serializer, text)
    } catch (_: IllegalArgumentException) {
        // SerializationException is one of these too.
        val aside = "$place$UNREADABLE"
        if (store.get(aside) == null) store.set(aside, text)
        key.default
    }
}

private const val UNREADABLE = ".unreadable"

internal suspend fun <T> writeUser(store: KeyValueStore, userId: Long, key: UserKey<T>, value: T): Unit =
    store.set(userKey(userId, key.name), coreJson.encodeToString(key.serializer, value))

/** Writes only while [userId] is still the active account. */
internal suspend fun <T> writeUserIfCurrent(store: KeyValueStore, userId: Long, key: UserKey<T>, value: T): Boolean {
    if (currentUser(store) != userId) return false
    writeUser(store, userId, key, value)
    return true
}

/** Makes [userId] the active account and deletes every other account's data first. True when there was any. */
internal suspend fun switchUser(store: KeyValueStore, userId: Long): Boolean {
    val previous = currentUser(store)
    if (previous == userId) return false
    val stale = store.keys("u:").filterNot { it.startsWith("u:$userId:") }
    if (stale.isNotEmpty()) store.remove(stale)
    store.writeJson(CURRENT_USER_KEY, userId)
    return previous != null || stale.isNotEmpty()
}

/**
 * Removes data of accounts that are neither active nor in [keep], left behind by a late write after a switch.
 * The keys are listed before the active account is read: a sync names the account first and writes its data after, so
 * a key in the list always belongs to an account that is already named. The other order deleted a first sync's data.
 */
internal suspend fun pruneOrphanUserKeys(store: KeyValueStore, keep: List<Long?> = emptyList()): List<String> {
    val keys = store.keys("u:")
    val allowed = (keep + currentUser(store)).filterNotNull().map { "u:$it:" }
    val orphans = keys.filterNot { key -> allowed.any(key::startsWith) }
    if (orphans.isNotEmpty()) store.remove(orphans)
    return orphans
}
