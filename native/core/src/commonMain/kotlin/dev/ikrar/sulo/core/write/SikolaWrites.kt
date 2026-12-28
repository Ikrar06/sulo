package dev.ikrar.sulo.core.write

import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.storage.writeUserIfCurrent
import kotlinx.serialization.Serializable

/** Bookkeeping of what Sulo wrote to SIKOLA: ids only, never content. */
@Serializable
public data class SikolaWrites(
    /** Activities SIKOLA refused a manual tick for; never tried again. */
    val noCompletion: List<Long>,
    /** Added task id to the id of the SIKOLA calendar event made for it. */
    val calendar: Map<String, Long>,
    /** Set from the first change of a submission until its end is known. Still there later: nobody saw how it ended. */
    val submitting: Submitting? = null,
    /** When the student took their work back in Sulo, by cmId. */
    val takenBack: Map<String, Long> = emptyMap(),
    /** When they handed in through Sulo, by cmId. For the group's work SIKOLA does not say who did. */
    val handedIn: Map<String, Long> = emptyMap(),
)

@Serializable
public data class Submitting(
    val cmid: Long,
    val at: Long,
    /** It was being taken back, not handed in. */
    val back: Boolean? = null,
)

internal suspend fun updateWrites(store: KeyValueStore, user: Long, change: (SikolaWrites) -> SikolaWrites) {
    writeUserIfCurrent(store, user, UserKeys.sikolaWrites, change(readUser(store, user, UserKeys.sikolaWrites)))
}

/** How a write that belongs to something else the user did (a tick, an opened piece of news) ended. */
public enum class WriteResult {
    SENT,

    /** Nothing to do: switched off, not chosen, or nothing SIKOLA knows. */
    SKIPPED,

    /** SIKOLA said no. */
    REFUSED,

    /** No answer, or not the right moment. Never tried again by itself. */
    FAILED,
}
