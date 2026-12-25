package dev.ikrar.sulo.shared

public enum class ScanSheetKind { INTRO, CLASSES, RECORDED, NOT_SEEN, PROBLEM }

/** [SIKOLA] and [SIGN_IN] lead out to a page of SIKOLA's, [SETTINGS] to the phone's own settings. */
public enum class ScanAction { AGREE, SCAN, CODE, SIKOLA, SIGN_IN, SETTINGS, CLOSE }

public enum class ScanButtonLook { MAIN, SOFT, PLAIN }

public data class ScanButton(val label: String, val action: ScanAction, val look: ScanButtonLook)

/** A class whose code can be typed. [now]: it is going on, so it stands first. */
public data class ScanClass(val id: String, val name: String, val initials: String, val color: CourseColor, val line: String, val now: Boolean)

public data class ScanSheet(
    val kind: ScanSheetKind,
    val title: String,
    val hint: String = "",
    val buttons: List<ScanButton> = emptyList(),
    val classes: List<ScanClass> = emptyList(),
    /** Where "Cek di SIKOLA" goes; empty when Sulo does not know the page. */
    val link: String = "",
)

/** The camera's screen. The code itself is never in here. */
public data class ScanView(
    /** "Mekanika Fluida, Ruang 105"; empty when no class is going on. */
    val course: String,
    val hint: String,
    /** What was read is not a code of SIKOLA's. */
    val refused: Boolean = false,
)

/** A code was taken: the whole screen, from "Mengirim presensi" to "Presensi berhasil". [ScanFlight] tells how it moves. */
public data class ScanMoment(
    val title: String,
    /** SIKOLA's own list has it. Never before. */
    val done: Boolean = false,
    val course: String = "",
    val line: String = "",
)

public data class ScanState(val camera: ScanView? = null, val moment: ScanMoment? = null, val sheet: ScanSheet? = null)

/** What became of a code that was held in front of the camera. */
public enum class ScanRead { TAKEN, REFUSED, IGNORED }
