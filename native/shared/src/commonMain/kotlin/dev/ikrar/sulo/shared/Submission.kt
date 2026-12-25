package dev.ikrar.sulo.shared

/** A file the student chose. Only its name and size: the file stays where it is until it is sent. */
public data class PickedFile(
    val name: String,
    /** Null: the phone could not tell, so the file cannot be read either. */
    val bytes: Long?,
)

/**
 * What the lecturer lets in. The form's word counts, read again before anything is sent: SIKOLA itself leaves out files
 * beyond the allowed number without a word, so nothing may go that does not fit.
 */
public data class FormRules(
    /** Files already handed in. A new one is added beside them; Sulo never removes any. */
    val fileCount: Int = 0,
    val maxFiles: Int = Int.MAX_VALUE,
    /** Null: SIKOLA sets no limit of its own. */
    val maxBytes: Long? = null,
    /** ".pdf", ".docx"; empty when any kind is fine. */
    val accepted: List<String> = emptyList(),
    /** The lecturer asks for a second step: saving alone leaves a draft, and what was handed in cannot be changed any more. */
    val drafts: Boolean = false,
    /** What SIKOLA wants agreed to before it takes the files, in its own words. Empty: nothing. */
    val statement: String = "",
)

public sealed interface FormAnswer {
    public data class Ready(val rules: FormRules) : FormAnswer

    /** No form on the page: closed, or not open to this student. */
    public data object Closed : FormAnswer

    /** Handed in for good: there is no form any more because SIKOLA takes no more changes. */
    public data object HandedIn : FormAnswer

    /** A form with parts Sulo does not know. Saving it could empty them, so SIKOLA's own page is used instead. */
    public data object Unsupported : FormAnswer

    public data object Failed : FormAnswer
}

public enum class SendAnswer {
    /** SIKOLA itself, asked again afterwards, says it is handed in, and counts all of the files. */
    SUBMITTED,

    /** All of the files are there, but SIKOLA still calls it a draft. */
    DRAFT,

    /** A file of this name is already there. */
    EXISTS,

    /** SIKOLA answered, but not every file is counted. */
    NOT_SAVED,
    CLOSED,
    UNSUPPORTED,

    /** Went wrong before the form was saved: nothing was handed in, so trying again is safe. */
    FAILED,

    /** Lost while the form was being saved: nobody knows whether it arrived. */
    CUT_OFF,
}

/** [file] is the one that is already there, by its place in what was sent; null when it is not about one of them. */
public data class SendResult(val answer: SendAnswer, val file: Int? = null)

/** What the student asked for. */
public data class SendOrder(
    val files: List<PickedFile>,
    /** False: only keep it as a draft. */
    val handIn: Boolean,
    /** Whether the student ticked SIKOLA's statement. Never set for them. */
    val agreed: Boolean,
)

/**
 * The way to SIKOLA's form. Each call follows a tap of the student's own, never a timer, and nothing here ever tries
 * again by itself. The trial has only a made-up one.
 */
public interface SubmissionGate {
    public suspend fun prepare(taskId: String): FormAnswer

    /**
     * Uploads the files one after another into the form's draft, telling [onStep] how many are there, and then saves the
     * form once. So a send that breaks off among the uploads has handed in nothing at all, never half of it. Where the
     * assignment has drafts it is handed in after that. At the end SIKOLA is asked for the status, and [verdictOf] says what
     * it means: handing in answers without an error even when it was refused.
     */
    public suspend fun send(taskId: String, order: SendOrder, onStep: (uploaded: Int, saved: Boolean) -> Unit): SendResult

    /** Hands in the draft that is there already, and asks for the status in the same way. */
    public suspend fun finish(taskId: String, agreed: Boolean): SendAnswer

    /**
     * After a send whose end nobody saw: only reads the status, and says through [verdictOf] what became of [files].
     * Sends nothing. [SendAnswer.CUT_OFF] when SIKOLA could not be asked this time either.
     */
    public suspend fun check(taskId: String, files: List<PickedFile>): SendAnswer
}

/** Everything that can stand between a file and "Terkumpul". */
internal enum class SubmitProblem {
    UNREADABLE, EMPTY, BAD_NAME, SAME_NAME, OVER_SULO, TOO_BIG, WRONG_TYPE, FULL, TOO_MANY, EXISTS, NOT_SAVED, DRAFT, HANDED_IN, CLOSED, UNSUPPORTED, FAILED, CUT_OFF
}

internal const val MB: Long = 1_024L * 1_024L

/** The largest file Sulo sends at all, whatever the assignment allows. The same as in 1.2.0. */
internal const val SULO_MAX_BYTES: Long = 50 * MB

/** The most files in one go, where the assignment allows more: each is a request of its own. SIKOLA's own usual limit. */
internal const val SULO_MAX_FILES: Int = 20

/** The name SIKOLA's file picker takes; the same rule as 1.2.0's `checkSubmitStep`. */
private val FILE_NAME = Regex("""[^\\/:*?"<>|\u0000-\u001f]{1,200}""")

/** Another name for the same file. Its ending stays, because the lecturer's limits go by it. */
internal fun PickedFile.renamed(text: String): PickedFile {
    val ending = endingOf(name)
    val base = text.trim().let { if (ending.isNotEmpty() && it.endsWith(ending, ignoreCase = true)) it.dropLast(ending.length) else it }
    return copy(name = base.trim() + ending)
}

/** ".PDF" as written in the name. */
internal fun endingOf(name: String): String = name.takeLast(extensionOf(name).length)

/** What is wrong with the file itself. Known without asking SIKOLA anything. */
internal fun problemOf(file: PickedFile): SubmitProblem? = when {
    file.bytes == null -> SubmitProblem.UNREADABLE
    file.bytes <= 0 -> SubmitProblem.EMPTY
    !FILE_NAME.matches(file.name) -> SubmitProblem.BAD_NAME
    file.bytes > SULO_MAX_BYTES -> SubmitProblem.OVER_SULO
    else -> null
}

/** Whether the file fits the assignment, before it is sent. */
internal fun problemOf(file: PickedFile, rules: FormRules): SubmitProblem? = when {
    rules.maxBytes != null && (file.bytes ?: 0) > rules.maxBytes -> SubmitProblem.TOO_BIG
    rules.accepted.isNotEmpty() && extensionOf(file.name) !in rules.accepted -> SubmitProblem.WRONG_TYPE
    else -> null
}

/** How many more files the assignment takes, as far as Sulo sends them in one go. */
internal fun roomIn(rules: FormRules): Int = (rules.maxFiles - rules.fileCount).coerceIn(0, SULO_MAX_FILES)

/** What stands in the way, and which of the files it is about, by their places. */
internal data class Obstacle(val problem: SubmitProblem, val which: Set<Int>)

/** One kind of trouble at a time. Without [rules] only what can be known before SIKOLA is asked anything. */
internal fun obstacleOf(files: List<PickedFile>, rules: FormRules?): Obstacle? {
    val all = files.indices.toSet()
    if (rules != null && rules.fileCount >= rules.maxFiles) return Obstacle(SubmitProblem.FULL, all)
    val problems = files.map { problemOf(it) ?: rules?.let { form -> problemOf(it, form) } }
    problems.firstOrNull { it != null }?.let { first -> return Obstacle(first, all.filterTo(mutableSetOf()) { problems[it] == first }) }
    val again = all.filterTo(mutableSetOf()) { i -> files.take(i).any { it.name == files[i].name } }
    if (again.isNotEmpty()) return Obstacle(SubmitProblem.SAME_NAME, again)
    return if (rules != null && files.size > roomIn(rules)) Obstacle(SubmitProblem.TOO_MANY, all) else null
}

/** ".pdf", or empty when the name has none. */
internal fun extensionOf(name: String): String =
    Regex("""\.[A-Za-z0-9]{1,10}$""").find(name)?.value?.lowercase().orEmpty()

/** "3,1 MB", "812 KB" */
internal fun sizeLabel(bytes: Long): String {
    if (bytes < MB) return "${maxOf(1L, (bytes + 512) / 1_024)} KB"
    val tenths = (bytes * 10 + MB / 2) / MB
    return if (tenths % 10 == 0L) "${tenths / 10} MB" else "${tenths / 10},${tenths % 10} MB"
}

internal fun PickedFile.asTaskFile(): TaskFile =
    TaskFile(name, extensionOf(name).drop(1).uppercase().ifEmpty { "File" }, bytes?.let(::sizeLabel).orEmpty())
