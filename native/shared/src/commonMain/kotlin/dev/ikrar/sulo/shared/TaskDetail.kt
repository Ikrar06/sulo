package dev.ikrar.sulo.shared

import kotlinx.datetime.TimeZone

/** The one large button. */
public enum class MainAction { SUBMIT, FINISH, HAND_IN_ON_SIKOLA, OPEN_ON_SIKOLA, ONLY_TICK }

/** The rows of "Pilihan lainnya". */
public enum class TaskAction { OPEN_SIKOLA, EDIT, CALENDAR, SNOOZE }

/** "Sisa waktu" over "3 jam". */
public data class TaskFigure(val label: String, val value: String)

/** A grey card with two lines, and a button when [button] is not empty. */
public data class TaskCard(val title: String, val hint: String, val button: String)

public data class TaskDetail(
    val id: String,
    val name: String,
    val course: String,
    val figures: List<TaskFigure>,
    /** The whole date of a deadline that is not today; the figures only have room for its time. */
    val dueLine: String,
    val done: Boolean,
    val instructions: String,
    val links: List<TextLink>,
    val files: List<TaskFile>,
    /** Null: nothing to be reminded of. */
    val reminder: TaskCard?,
    /** The student's own deadline, offered only when the lecturer gave none. */
    val personalDue: TaskCard?,
    val dueAt: Long?,
    val steps: List<TaskStep>,
    /** "1 dari 3", empty without steps. */
    val stepCount: String,
    val canAddStep: Boolean,
    val note: String,
    /** Right above the button: what may be handed in, or why there is no file to choose. Empty when neither needs words. */
    val explanation: String,
    val handedInFiles: List<TaskFile>,
    /** Over those files: handed in, or still a draft. */
    val filesTitle: String,
    val grade: String?,
    val main: MainAction,
    val menu: List<TaskAction>,
    val link: String,
    val own: Boolean,
    val snoozed: Boolean,
    /** What is handed in can be replaced, or taken back altogether. */
    val canChange: Boolean = false,
    /** There is room for one more file beside those handed in, as far as Sulo knows; the form is read before one is sent. */
    val canAddFile: Boolean = false,
) {
    /** Never the last one: that is taking everything back. */
    public val canRemoveFile: Boolean get() = canChange && handedInFiles.size > 1

    /** A finished task shows what was written, but no longer asks for more. */
    public val showsSteps: Boolean get() = !done || steps.isNotEmpty()
    public val showsNote: Boolean get() = !done || note.isNotEmpty()
}

internal fun detailOf(task: SuloTask, now: Long, zone: TimeZone, submitOn: Boolean, by: ReminderSettings = ReminderSettings()): TaskDetail {
    val due = task.due
    val waiting = !task.done && due != null && due > now
    val snoozed = waiting && task.snoozedUntil != null && task.snoozedUntil > now && task.snoozedUntil < due
    val isDraft = task.draft.isNotEmpty()
    val canChange = submitOn && task.mayChange(now)
    val canSnooze = waiting && by.on && (snoozed || snoozeOptions(due, now, zone, by).isNotEmpty())
    return TaskDetail(
        id = task.id,
        name = task.name,
        course = task.course,
        figures = figures(task, now, zone),
        dueLine = if (task.done || due == null || isToday(due, now, zone)) "" else fullLabel(due, zone),
        done = task.done,
        instructions = task.instructions,
        links = task.links,
        files = task.files,
        reminder = when {
            !waiting -> null
            !by.on -> TaskCard(Texts.REMINDERS_OFF, Texts.REMINDERS_OFF_HINT, "")
            else -> reminderCard(nextReminder(due, task.snoozedUntil, now, zone, by), canSnooze, now, zone)
        },
        personalDue = if (task.own || task.done || task.dueAt != null) null else personalCard(task.personalDueAt, zone),
        dueAt = due,
        steps = task.steps,
        stepCount = if (task.steps.isEmpty()) "" else "${task.steps.count { it.done }} dari ${task.steps.size}",
        canAddStep = !task.done && task.steps.size < Limits.STEPS,
        note = task.note,
        explanation = when {
            isDraft && submitOn -> ""
            task.done || task.own -> ""
            task.handIn == HandIn.ON_SIKOLA -> Texts.ON_SIKOLA
            !submitOn -> Texts.SUBMIT_OFF
            else -> task.limits?.let { "Tugas ini menerima ${SubmitTexts.limits(it)}." }.orEmpty()
        },
        handedInFiles = if (isDraft) task.draft.map { it.asTaskFile() } else task.handedInFiles,
        filesTitle = if (isDraft) Texts.DRAFT_FILES else Texts.HANDED_IN,
        grade = task.grade,
        main = when {
            task.own -> MainAction.ONLY_TICK
            isDraft -> if (submitOn && !task.draftElsewhere) MainAction.FINISH else MainAction.HAND_IN_ON_SIKOLA
            task.done -> MainAction.OPEN_ON_SIKOLA
            task.handIn == HandIn.ON_SIKOLA || !submitOn -> MainAction.HAND_IN_ON_SIKOLA
            else -> MainAction.SUBMIT
        },
        menu = listOfNotNull(
            if (task.own) TaskAction.EDIT else TaskAction.OPEN_SIKOLA,
            TaskAction.CALENDAR.takeIf { due != null && !task.done },
            TaskAction.SNOOZE.takeIf { canSnooze },
        ),
        link = task.link,
        own = task.own,
        snoozed = snoozed,
        canChange = canChange,
        canAddFile = canChange && (task.limits == null || task.handedInFiles.size < task.limits.maxFiles),
    )
}

private fun figures(task: SuloTask, now: Long, zone: TimeZone): List<TaskFigure> {
    val due = task.due
    val status = TaskFigure("Status", Texts.status(task))
    return when {
        // How late a finished task would have been is nobody's business any more.
        task.done && task.handedInAt != null -> listOf(TaskFigure("Terkumpul", dateLabel(task.handedInAt, zone)), status)
        task.done && due != null -> listOf(TaskFigure("Tenggat", dateLabel(due, zone)), status)
        task.done -> listOf(status)
        due == null -> listOf(TaskFigure("Tenggat", "Belum ada"), status)
        task.isPast -> listOf(TaskFigure("Tenggat", dateLabel(due, zone)), status)
        else -> listOf(
            if (due < now) TaskFigure("Terlambat", spanLabel(now - due)) else TaskFigure("Sisa waktu", spanLabel(due - now)),
            TaskFigure("Tenggat", clockLabel(due, zone)),
            status,
        )
    }
}

private fun reminderCard(next: Reminder?, canChange: Boolean, now: Long, zone: TimeZone): TaskCard {
    val button = if (canChange) "Ubah" else ""
    if (next == null) return TaskCard("Tidak ada pengingat lagi", "Tenggatnya sudah dekat", button)
    val title = next.beforeDue?.let { "${spanLabel(it)} sebelum tenggat" } ?: "Pengingat ditunda"
    return TaskCard(title, momentLabel(next.at, now, zone), button)
}

private fun personalCard(at: Long?, zone: TimeZone): TaskCard =
    if (at == null) {
        TaskCard("Pasang tenggat sendiri", "Dosen belum memberi tenggat", "Pasang")
    } else {
        TaskCard("${dayLabel(at, zone)}, ${clockLabel(at, zone)}", "Tenggat dari kamu sendiri", "Ubah")
    }
