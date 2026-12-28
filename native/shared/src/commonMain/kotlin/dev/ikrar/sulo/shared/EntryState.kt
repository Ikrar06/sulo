package dev.ikrar.sulo.shared

public enum class EntryTone { RED, ORANGE, BLUE }

/** A task on the first page of the introduction. */
public data class EntryCard(val title: String, val course: String, val due: String, val tone: EntryTone)

public data class EntryNotice(val title: String, val line: String)

/** [button] empty: "Terhubung" stands there. */
public data class EntryAccount(val account: Account, val line: String, val optional: Boolean, val button: String)

/** What the first reading goes through, in this order. */
public enum class ReadPart(internal val title: String) { TASKS("Tugas"), COURSES("Mata kuliah"), CALENDAR("Kalender"), ATTENDANCE("Presensi") }

public enum class PartStands { DONE, NOW, LATER }

public data class EntryPart(val part: ReadPart, val title: String, val line: String, val stands: PartStands)

public data class EntryCourse(val id: String, val name: String, val initials: String, val color: CourseColor, val line: String, val chosen: Boolean)

public data class EntryState(
    val step: EntryStep,
    /** Whether anything of Sulo itself may be seen behind it. */
    val open: Boolean,
    /** Of the introduction; -1 elsewhere. */
    val page: Int,
    val canBack: Boolean,
    val canSkip: Boolean,
    /** Of the questions: which one this is, and how many there are. 0 of 0 elsewhere. */
    val at: Int,
    val of: Int,
    val accounts: List<EntryAccount>,
    val signedIn: Boolean,
    val note: String,
    /** Its official page is open. */
    val signIn: Account?,
    /** Another student's account was used to sign in. */
    val other: Boolean,
    val parts: List<EntryPart>,
    val failed: Boolean,
    val courses: List<EntryCourse>,
    val older: List<EntryCourse>,
    val coursesLine: String,
    val coursesButton: String,
    val canGoOn: Boolean,
    val readyTitle: String,
    val readyHead: String,
    val readyLine: String,
)
