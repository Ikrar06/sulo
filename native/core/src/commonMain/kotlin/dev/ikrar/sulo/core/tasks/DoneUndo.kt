package dev.ikrar.sulo.core.tasks

/** How long "Urungkan" is offered. */
public const val UNDO_MS: Int = 5000

/**
 * A task marked done stays in its place for [UNDO_MS] with one message. A later mark takes the message over; the
 * earlier one stays done.
 */
public data class UndoState(
    /** The task the message can bring back; null while there is none. */
    val toast: Long? = null,
    /** Rows kept although the filter would hide them. */
    val lingering: List<Long> = emptyList(),
) {
    public fun marked(eventId: Long): UndoState = UndoState(eventId, lingering - eventId + eventId)
    public fun undone(): UndoState = if (toast == null) this else UndoState(null, lingering - toast)
    public fun expired(eventId: Long): UndoState = UndoState(toast.takeIf { it != eventId }, lingering - eventId)
}
