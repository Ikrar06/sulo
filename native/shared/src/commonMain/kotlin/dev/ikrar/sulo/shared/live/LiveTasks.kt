package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.courses.sikolaName
import dev.ikrar.sulo.core.html.TextRun
import dev.ikrar.sulo.core.materials.SikolaFile
import dev.ikrar.sulo.core.model.CourseRecord
import dev.ikrar.sulo.core.model.Task
import dev.ikrar.sulo.core.model.TaskLocalState
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.tasks.AssignGrade
import dev.ikrar.sulo.core.tasks.GradeKind
import dev.ikrar.sulo.core.tasks.HandInLimits
import dev.ikrar.sulo.core.tasks.OwnTask
import dev.ikrar.sulo.core.tasks.TaskDetails
import dev.ikrar.sulo.core.tasks.isOwnTask
import dev.ikrar.sulo.core.tasks.applyPersonalDue
import dev.ikrar.sulo.core.tasks.withOwnTasks
import dev.ikrar.sulo.core.write.recordOf
import dev.ikrar.sulo.shared.FormRules
import dev.ikrar.sulo.shared.HandIn
import dev.ikrar.sulo.shared.PickedFile
import dev.ikrar.sulo.shared.SuloTask
import dev.ikrar.sulo.shared.TaskFile
import dev.ikrar.sulo.shared.TaskStep
import dev.ikrar.sulo.shared.TextLink
import dev.ikrar.sulo.shared.Texts
import dev.ikrar.sulo.shared.asTaskFile
import dev.ikrar.sulo.shared.extensionOf
import dev.ikrar.sulo.shared.sizeLabel

/** All the core keeps about one account's tasks. */
internal class KeptTasks(
    val courses: List<CourseRecord> = emptyList(),
    val tasks: List<Task> = emptyList(),
    val own: List<OwnTask> = emptyList(),
    val states: Map<String, TaskLocalState> = emptyMap(),
    /** By cmId. */
    val details: Map<String, TaskDetails> = emptyMap(),
    /** By cmId. */
    val grades: Map<String, AssignGrade> = emptyMap(),
    val readAt: Long? = null,
)

/** Those of [ids] as the reminders see them: with the student's own deadline where there is one. */
internal fun KeptTasks.pending(ids: Set<String>): List<Task> =
    applyPersonalDue(withOwnTasks(tasks, own), states).tasks.filter { it.eventId.toString() in ids }

internal suspend fun readTasks(store: KeyValueStore, user: Long): KeptTasks = KeptTasks(
    courses = readUser(store, user, UserKeys.courses),
    tasks = readUser(store, user, UserKeys.tasks),
    own = readUser(store, user, UserKeys.ownTasks),
    states = readUser(store, user, UserKeys.taskState),
    details = readUser(store, user, UserKeys.taskDetails),
    grades = readUser(store, user, UserKeys.taskGrades).mapNotNull { (cmId, entry) -> entry.grade?.let { cmId to it } }.toMap(),
    readAt = readUser(store, user, UserKeys.sync).lastSyncAt,
)

/** As the screens draw them. A task of a course that is no longer kept is left out: nobody could say what it is of. */
internal fun tasksOf(kept: KeptTasks): List<SuloTask> {
    val names = kept.courses.associate { it.id to sikolaName(it) }
    return withOwnTasks(kept.tasks, kept.own).mapNotNull { task ->
        val course = names[task.courseId] ?: if (isOwnTask(task)) Texts.OWN_COURSE else return@mapNotNull null
        val cmId = task.cmId?.toString()
        asSuloTask(task, course, kept.states[task.eventId.toString()], kept.details[cmId], kept.grades[cmId])
    }
}

private fun asSuloTask(task: Task, course: String, state: TaskLocalState?, details: TaskDetails?, grade: AssignGrade?): SuloTask {
    val isPast = task.pastWindow == true
    val isDoneOnSikola = task.missingSince != null && !isPast
    val isTicked = state?.doneManually == true
    val record = recordOf(state, task)
    val files = record?.files.orEmpty().map { PickedFile(it.name, it.size) }
    val written = writtenOf(details?.text.orEmpty())
    return SuloTask(
        id = task.eventId.toString(),
        name = task.name,
        course = course,
        dueAt = task.dueAt,
        done = isDoneOnSikola || isTicked,
        instructions = written.text,
        links = written.links,
        files = details?.files.orEmpty().map(::fileOf),
        handIn = handInOf(task, details),
        link = task.url,
        personalDueAt = state?.customDueAt,
        note = state?.note.orEmpty(),
        steps = state?.steps.orEmpty().map { TaskStep(it.id, it.text, it.done) },
        snoozedUntil = state?.snoozedUntil,
        handedInAt = record?.at?.takeIf { !record.draft },
        handedInFiles = if (record?.draft == false) files.map { it.asTaskFile() } else emptyList(),
        draft = if (record?.draft == true) files else emptyList(),
        draftElsewhere = record?.let { it.draft && it.elsewhere } == true,
        tickedAt = state?.doneAt?.takeIf { isTicked },
        grade = grade?.takeIf { it.kind == GradeKind.GRADED }?.text,
        limits = details?.limits?.let(::rulesOf),
        isPast = isPast,
        isDoneOnSikola = isDoneOnSikola,
    )
}

/** Only an assignment that takes files, as far as Sulo knows. Its form is read again before anything is sent. */
private fun handInOf(task: Task, details: TaskDetails?): HandIn = when {
    isOwnTask(task) -> HandIn.NOWHERE
    task.module != ASSIGN || details != null && (details.isElsewhere || details.takesNothing) -> HandIn.ON_SIKOLA
    else -> HandIn.UPLOAD
}

/** Null when SIKOLA names a kind of file and not its endings: better no sentence than half of one. */
private fun rulesOf(limits: HandInLimits): FormRules? =
    limits.accepted?.let { FormRules(maxFiles = limits.maxFiles, maxBytes = limits.maxBytes, accepted = it) }

internal fun fileOf(file: SikolaFile): TaskFile =
    TaskFile(file.name, extensionOf(file.name).drop(1).uppercase().ifEmpty { "File" }, file.size?.let(::sizeLabel).orEmpty())

internal class Written(val text: String, val links: List<TextLink>)

/** One text with an empty line between paragraphs, and where its links are. */
internal fun writtenOf(paragraphs: List<List<TextRun>>): Written {
    val text = StringBuilder()
    val links = mutableListOf<TextLink>()
    for (paragraph in paragraphs) {
        if (text.isNotEmpty()) text.append("\n\n")
        for (run in paragraph) {
            val start = text.length
            text.append(run.text)
            run.href?.let { links += TextLink(start, text.length, it) }
        }
    }
    return Written(text.toString(), links)
}

private const val ASSIGN = "assign"
