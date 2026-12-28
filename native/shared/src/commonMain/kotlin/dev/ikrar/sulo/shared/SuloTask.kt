package dev.ikrar.sulo.shared

/** Every time in the core is unix seconds (UTC); the clock is always handed in, so tests own it. */
public fun interface SuloClock {
    public fun now(): Long
}

/** Where a task is handed in, which decides the main button. */
public enum class HandIn {
    /** A file, chosen in Sulo. */
    UPLOAD,
    /** A quiz or a form: only on SIKOLA's own page. */
    ON_SIKOLA,
    /** A task the student added. */
    NOWHERE,
}

public data class SuloTask(
    val id: String,
    val name: String,
    val course: String,
    /** Null: the lecturer set no deadline. */
    val dueAt: Long?,
    val done: Boolean = false,
    val instructions: String = "",
    /** The links in [instructions]. */
    val links: List<TextLink> = emptyList(),
    /** What the lecturer put with it. */
    val files: List<TaskFile> = emptyList(),
    val handIn: HandIn = HandIn.UPLOAD,
    /** The task's page on SIKOLA; empty when it has none. */
    val link: String = "",
    /** Stands in for a missing deadline, never for a real one. */
    val personalDueAt: Long? = null,
    val note: String = "",
    val steps: List<TaskStep> = emptyList(),
    val snoozedUntil: Long? = null,
    val handedInAt: Long? = null,
    val handedInFiles: List<TaskFile> = emptyList(),
    /** When the student ticked it in Sulo; null for a task finished on SIKOLA. */
    val tickedAt: Long? = null,
    /** As shown on SIKOLA, "85,5 / 100". Null: none has been read. */
    val grade: String? = null,
    /** What the lecturer lets in, as the list of assignments tells it. Null: not known until the form is read. */
    val limits: FormRules? = null,
    /** Saved on SIKOLA but not handed in yet, whether through Sulo or on SIKOLA itself. */
    val draft: List<PickedFile> = emptyList(),
    /** Only SIKOLA itself can hand that draft in. */
    val draftElsewhere: Boolean = false,
    /** Due so long ago that SIKOLA lists it no more, and nobody can say whether it was handed in: neither open nor done. */
    val isPast: Boolean = false,
    /** SIKOLA itself counts it as finished, so a tick here cannot open it again. */
    val isDoneOnSikola: Boolean = false,
) {
    public val own: Boolean get() = handIn == HandIn.NOWHERE

    /** The deadline Sulo works with. */
    public val due: Long? get() = dueAt ?: personalDueAt

    /** Only before the deadline and before a grade (owner's decision, 27 Dec 2026), and only what Sulo can name. */
    internal fun mayChange(now: Long): Boolean =
        handIn == HandIn.UPLOAD && handedInFiles.isNotEmpty() && draft.isEmpty() && grade == null && !isPast && (dueAt == null || dueAt > now)
}

/** [start] until [end] of a text goes to [url]. */
public data class TextLink(val start: Int, val end: Int, val url: String)

public data class TaskStep(val id: String, val text: String, val done: Boolean = false)

public data class TaskFile(
    val name: String,
    /** "PDF", as drawn on the paper. */
    val kind: String,
    /** "2,4 MB"; empty when SIKOLA does not say. */
    val size: String,
    /** Kept on this device. */
    val isSaved: Boolean = false,
) {
    /** Which icon it has, wherever it is shown. A lecturer's file often goes by a title without an ending; then [kind] tells. */
    public val look: FileKind get() = fileKindOf(name).takeIf { it != FileKind.OTHER } ?: fileKindOf("file.$kind")
}
