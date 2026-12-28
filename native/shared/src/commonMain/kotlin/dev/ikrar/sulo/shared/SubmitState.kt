package dev.ikrar.sulo.shared

import kotlinx.datetime.TimeZone

public enum class SubmitStage { CHECKING, ASKING, CONFIRM, NAMING, SENDING, DRAFT, PROBLEM }

/** What a line of the confirmation is about, which decides its icon and colour. */
public enum class PointKind { TASK, ON_TIME, LATE, LIMITS, BESIDE, SWAP, STAYS, GRADED, LOCKS }

/** One line of the confirmation; [strong] stands out between the other two. */
public data class SubmitPoint(val kind: PointKind, val before: String, val strong: String = "", val after: String = "")

/**
 * What a button of the sheet does. Choosing a file, opening SIKOLA or its sign-in page and taking over the typed name ([NAME]) are the
 * phone's own work, the rest the store's.
 */
public enum class SubmitAsk { SEND, SAVE_DRAFT, FINISH, AGREE, CHECK_AGAIN, DROP, RENAME, NAME, BACK, PICK, OPEN_SIKOLA, SIGN_IN, TAKE_BACK, LOOK_AGAIN, CLOSE }

public enum class ButtonLook { EMBER, SOFT, PLAIN }

public data class SubmitButton(val label: String, val ask: SubmitAsk, val look: ButtonLook, val enabled: Boolean = true)

/** Where a file is while they are being sent one after another. */
public enum class FileMark { NONE, SENDING, SENT }

/** A file's line in the sheet; [place] is its own among all that were chosen. */
public data class SheetFile(val file: TaskFile, val mark: FileMark, val canRemove: Boolean, val canRename: Boolean, val place: Int)

/** "Ganti nama": [text] is what the field starts with, [ending] stands behind it and stays. */
public data class NameField(val text: String, val ending: String)

/** The sheet over a task while files are on their way. */
public data class SubmitSheet(
    val taskId: String,
    val stage: SubmitStage,
    val title: String,
    /** Those the sheet is about: all of them, or only the ones something is wrong with. */
    val files: List<SheetFile>,
    /** "Ganti", beside a file that is alone. */
    val canChange: Boolean,
    /** "Tambah file", while the assignment has room for more. */
    val canAdd: Boolean,
    /** "Masih bisa 2 lagi", empty where the assignment sets no number. */
    val room: String,
    /** On a card of its own, as in the confirmation; without one in the short messages. */
    val boxed: Boolean,
    val points: List<SubmitPoint>,
    val hint: String,
    /** What the main button says while there is nothing to press. */
    val busy: String,
    val buttons: List<SubmitButton>,
    val link: String,
    /** SIKOLA's own words with a box to tick; empty when it asks for nothing. */
    val statement: String = "",
    val agreed: Boolean = false,
    /** Only in [SubmitStage.NAMING]. */
    val naming: NameField? = null,
) {
    /** While a file is being saved the sheet stays: leaving would only hide what happens to it. */
    public val locked: Boolean get() = stage == SubmitStage.SENDING
}

public data class NextTask(val id: String, val line: String)

/** The page after the files have arrived. Written once, so its times do not run on while it is open. */
public data class Receipt(
    val taskId: String,
    val files: List<TaskFile>,
    /** The file's name, or how many there are and how large together. */
    val fileTitle: String,
    /** Its kind and size, or the names. */
    val fileLine: String,
    val received: String,
    val name: String,
    val course: String,
    val due: String,
    val onTime: Boolean,
    val link: String,
    val next: NextTask?,
)

public data class SubmitState(val sheet: SubmitSheet? = null, val receipt: Receipt? = null)

/** Grey lines where the confirmation's lines will come, about as long as those. */
public object SubmitSkeleton {
    public val points: List<List<Int>> = listOf(listOf(286, 118), listOf(214), listOf(178))
}

/** [saved]: the files are on SIKOLA already, so its limits are behind them. */
internal fun pointsOf(task: SuloTask, rules: FormRules, now: Long, saved: Boolean = false, drop: TaskFile? = null): List<SubmitPoint> = listOfNotNull(
    SubmitPoint(PointKind.TASK, "Masuk ke ", task.name, ", ${task.course}"),
    task.dueAt?.let {
        if (it < now) SubmitPoint(PointKind.LATE, SubmitTexts.LATE)
        else SubmitPoint(PointKind.ON_TIME, "Tepat waktu, masih ${spanLabel(it - now)} lagi")
    },
    if (saved) null else SubmitPoint(PointKind.LIMITS, SubmitTexts.FITS),
    if (drop != null) SubmitPoint(PointKind.SWAP, TakeBackTexts.IN_PLACE_OF, drop.name)
    else if (rules.fileCount > 0 && !saved) SubmitPoint(PointKind.BESIDE, "Ditambahkan ke ${rules.fileCount} file yang sudah ada") else null,
    if (task.grade != null) SubmitPoint(PointKind.GRADED, SubmitTexts.GRADED) else null,
    when {
        rules.drafts -> SubmitPoint(PointKind.LOCKS, "Setelah dikirim, ", "tidak bisa diubah lagi")
        rules.mayLock && !saved -> SubmitPoint(PointKind.LOCKS, SubmitTexts.MAY_LOCK)
        else -> null
    },
)

/** Taking one file out of those that are handed in. */
internal fun removalPoints(task: SuloTask, rules: FormRules): List<SubmitPoint> = listOf(
    SubmitPoint(PointKind.TASK, "Dari ", task.name, ", ${task.course}"),
    SubmitPoint(PointKind.STAYS, TakeBackTexts.othersStay(rules.fileCount)),
)

/** [bad]: how many files it is about; [others]: whether there are any it is not about. */
internal fun buttonsOf(problem: SubmitProblem, bad: Int, others: Boolean, removing: Boolean = false): List<SubmitButton> {
    fun ember(label: String, ask: SubmitAsk) = SubmitButton(label, ask, ButtonLook.EMBER)
    val toSikola = SubmitButton(Texts.OPEN_SIKOLA, SubmitAsk.OPEN_SIKOLA, ButtonLook.SOFT)
    val cancel = SubmitButton(Texts.CANCEL, SubmitAsk.CLOSE, ButtonLook.PLAIN)
    val close = cancel.copy(label = Texts.CLOSE)
    // What is fine need not be chosen all over again.
    val otherFile = if (others) ember(SubmitTexts.without(bad), SubmitAsk.DROP) else ember(SubmitTexts.OTHER_FILE, SubmitAsk.PICK)
    return when (problem) {
        SubmitProblem.UNREADABLE, SubmitProblem.EMPTY, SubmitProblem.TOO_BIG, SubmitProblem.WRONG_TYPE -> listOf(otherFile, cancel)
        SubmitProblem.BAD_NAME, SubmitProblem.EXISTS, SubmitProblem.SAME_NAME ->
            // With several, each is renamed from its own line.
            if (bad == 1) listOf(ember(SubmitTexts.RENAME, SubmitAsk.RENAME), otherFile.copy(look = ButtonLook.SOFT), cancel)
            else listOf(otherFile, cancel)
        SubmitProblem.OVER_SULO -> listOf(otherFile, toSikola, cancel)
        SubmitProblem.TOO_MANY -> listOf(cancel)
        SubmitProblem.FULL, SubmitProblem.CLOSED, SubmitProblem.HANDED_IN, SubmitProblem.UNSUPPORTED, SubmitProblem.GONE -> listOf(toSikola, close)
        SubmitProblem.NOT_SAVED, SubmitProblem.UNCONFIRMED, SubmitProblem.DRAFT_ELSEWHERE -> listOf(ember(SubmitTexts.CHECK, SubmitAsk.OPEN_SIKOLA), close)
        SubmitProblem.DRAFT -> listOf(ember(SubmitTexts.SEND_NOW, SubmitAsk.FINISH), cancel.copy(label = SubmitTexts.LATER))
        SubmitProblem.SIGN_IN ->
            listOf(ember(SubmitTexts.SIGN_IN, SubmitAsk.SIGN_IN), SubmitButton(SubmitTexts.TRY_AGAIN, SubmitAsk.CHECK_AGAIN, ButtonLook.SOFT), cancel)
        SubmitProblem.FAILED -> listOf(ember(SubmitTexts.TRY_AGAIN, SubmitAsk.CHECK_AGAIN), cancel)
        SubmitProblem.CUT_OFF -> listOf(
            ember(SubmitTexts.CHECK, SubmitAsk.OPEN_SIKOLA),
            if (removing) SubmitButton(TakeBackTexts.LOOK, SubmitAsk.CHECK_AGAIN, ButtonLook.SOFT)
            else if (bad > 0) SubmitButton(SubmitTexts.SEND_AGAIN, SubmitAsk.CHECK_AGAIN, ButtonLook.SOFT)
            else SubmitButton(SubmitTexts.FILE_AGAIN, SubmitAsk.PICK, ButtonLook.SOFT),
            close,
        )
    }
}

/** The file's name, or how many there are and, when all of them are known, how large together. */
internal fun filesTitle(files: List<PickedFile>): String = files.singleOrNull()?.name
    ?: ("${files.size} file" + if (files.all { it.bytes != null }) ", ${sizeLabel(files.sumOf { it.bytes ?: 0 })}" else "")

/** Its kind and size, or the names. */
internal fun filesLine(files: List<PickedFile>): String =
    files.singleOrNull()?.asTaskFile()?.let { file -> listOf(file.kind, file.size).filter { it.isNotEmpty() }.joinToString(", ") }
        ?: SubmitTexts.names(files.map { it.name })

internal fun receiptOf(task: SuloTask, files: List<PickedFile>, at: Long, others: List<SuloTask>, zone: TimeZone): Receipt {
    val due = task.dueAt
    val onTime = due != null && due >= at
    val shown = files.map { it.asTaskFile() }
    return Receipt(
        taskId = task.id,
        files = shown,
        fileTitle = filesTitle(files),
        fileLine = filesLine(files),
        received = SubmitTexts.received(clockLabel(at, zone)),
        name = task.name,
        course = task.course,
        due = when {
            due == null -> Texts.NO_DUE
            onTime -> "${insideLabel(due, at, zone, today = "")}, masih ${spanLabel(due - at)}"
            else -> "${dateLabel(due, zone)}, lewat ${spanLabel(at - due)}"
        },
        onTime = onTime,
        link = task.link,
        next = nextOf(others, at)?.let { NextTask(it.id, nextLine(it, at, zone)) },
    )
}

/** The nearest deadline still ahead; one that has passed only when nothing else waits. */
private fun nextOf(tasks: List<SuloTask>, now: Long): SuloTask? {
    val waiting = tasks.filter { !it.done && it.due != null }.sortedBy { it.due }
    return waiting.firstOrNull { it.due!! >= now } ?: waiting.firstOrNull()
}

private fun nextLine(task: SuloTask, now: Long, zone: TimeZone): String {
    val due = task.due!!
    return "${task.name}, ${if (due < now) "terlambat ${spanLabel(now - due)}" else insideLabel(due, now, zone, today = "hari ini ")}"
}

/** Inside a sentence: "besok 23.59", "Rabu 17.00", "27 Nov 16.00". */
internal fun insideLabel(at: Long, now: Long, zone: TimeZone, today: String): String {
    val clock = clockLabel(at, zone)
    if (isToday(at, now, zone)) return "$today$clock"
    return "${dueLabel(at, now, zone).replace("Besok", "besok")} $clock"
}
