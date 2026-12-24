package dev.ikrar.sulo.shared

/** Limits for what the student writes, so a stray paste cannot fill the phone. */
public object Limits {
    public const val TITLE: Int = 120
    public const val STEP: Int = 200
    public const val STEPS: Int = 30
    public const val NOTE: Int = 2_000
}

/** What the "Tambah tugas" sheet holds. */
public data class OwnTaskDraft(
    val title: String = "",
    /** Empty: no course. */
    val course: String = "",
    val dueAt: Long? = null,
) {
    public val ready: Boolean get() = cleanTitle(title) != null
}

private val SPACES = Regex("\\s+")

/** Trimmed, single spaces, at most [Limits.TITLE]; null when nothing is left. */
internal fun cleanTitle(raw: String): String? =
    raw.replace(SPACES, " ").trim().take(Limits.TITLE).trim().ifEmpty { null }

/** Blank text and a full list change nothing. */
internal fun SuloTask.withStep(id: String, text: String): SuloTask {
    val clean = text.trim().take(Limits.STEP)
    if (clean.isEmpty() || steps.size >= Limits.STEPS) return this
    return copy(steps = steps + TaskStep(id, clean))
}

internal fun SuloTask.withStepToggled(stepId: String): SuloTask =
    copy(steps = steps.map { if (it.id == stepId) it.copy(done = !it.done) else it })

internal fun SuloTask.withoutStep(stepId: String): SuloTask = copy(steps = steps.filter { it.id != stepId })

/** An empty title leaves the old one. */
internal fun SuloTask.withDraft(draft: OwnTaskDraft): SuloTask = copy(
    name = cleanTitle(draft.title) ?: name,
    course = draft.course.ifEmpty { Texts.OWN_COURSE },
    dueAt = draft.dueAt,
    // A snooze belongs to the deadline it was chosen for.
    snoozedUntil = snoozedUntil.takeIf { draft.dueAt == dueAt },
)

internal fun SuloTask.asDraft(): OwnTaskDraft =
    OwnTaskDraft(name, if (course == Texts.OWN_COURSE) "" else course, dueAt)
