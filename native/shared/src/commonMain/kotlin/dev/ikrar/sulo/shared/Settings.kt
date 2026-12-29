package dev.ikrar.sulo.shared

/** A setting with one short word on the screen. */
public interface Choice {
    public val label: String
}

public enum class ThemeChoice(override val label: String) : Choice { LIGHT("Terang"), DARK("Gelap"), PHONE("Otomatis") }

public enum class LanguageChoice(override val label: String) : Choice { INDONESIAN("Indonesia"), ENGLISH("English"), PHONE("Otomatis") }

/** [scale] null follows the phone, but never past [MOST]: the pages are drawn for their own size. */
public enum class TextSize(override val label: String, public val scale: Float?) : Choice {
    SMALL("Kecil", 0.9f),
    USUAL("Biasa", null),
    LARGE("Besar", 1.3f),
    LARGEST("Sangat besar", 1.5f),
    ;

    public companion object {
        public const val MOST: Float = 1.15f
    }
}

public enum class MotionChoice(override val label: String) : Choice { AUTO("Otomatis"), FULL("Penuh"), LIGHT("Ringan") }

/** [file]: its name without an ending. Empty: nothing of Sulo's own to play. */
public enum class NoticeSound(override val label: String, public val file: String) : Choice {
    ONE("Suara 1", "notif_1"),
    TWO("Suara 2", "notif_2"),
    THREE("Suara 3", "notif_3"),
    FOUR("Suara 4", "notif_4"),
    DEVICE("Bawaan perangkat", ""),
    SILENT("Tanpa suara", ""),
}

/** How long before a deadline Sulo speaks up. The longest first. */
public enum class ReminderStage(override val label: String, internal val seconds: Long) : Choice {
    DAYS_3("3 hari", 3 * 86_400L),
    DAY_1("1 hari", 86_400L),
    HOURS_6("6 jam", 6 * 3_600L),
    HOURS_3("3 jam", 3 * 3_600L),
    HOUR_1("1 jam", 3_600L),
}

/** Which dates of the campus are worth a reminder. */
public enum class CampusGroup(public val title: String, public val hint: String) {
    KRS_AND_FEES("KRS dan UKT", "Pengisian KRS dan batas pembayaran"),
    EXAMS("Ujian", "UTS dan UAS"),
    LIMITS("Batas penting lainnya", "Pembatalan, mundur, sanggah nilai"),
    DAYS_OFF("Hari libur", "Dikabarkan sehari sebelumnya"),
}

/** Times are minutes of the day. */
public data class ReminderSettings(
    val on: Boolean = true,
    val stages: Set<ReminderStage> = setOf(ReminderStage.DAYS_3, ReminderStage.DAY_1, ReminderStage.HOURS_3),
    val quiet: Boolean = true,
    val quietFrom: Int = 22 * 60,
    val quietUntil: Int = 6 * 60,
    /** The last stage comes even then: deadlines at 23.59 are common. */
    val lastAtNight: Boolean = true,
    /** Of the morning summary, and of "Besok pagi" when a reminder is put off. */
    val morning: Int = 7 * 60,
)

/** Everything the student chose, as 1.2.0 starts out. */
public data class Settings(
    /** Empty: the name from SIKOLA. */
    val nickname: String = "",
    /** The year someone started. It decides which rules for MKPK count. */
    val year: Int? = null,
    val theme: ThemeChoice = ThemeChoice.PHONE,
    val language: LanguageChoice = LanguageChoice.PHONE,
    val textSize: TextSize = TextSize.USUAL,
    val motion: MotionChoice = MotionChoice.AUTO,
    val reminders: ReminderSettings = ReminderSettings(),
    val morningSummary: Boolean = false,
    val watch: Boolean = false,
    val sound: NoticeSound = NoticeSound.ONE,
    /** Sulo's own sounds: "Terkumpul" and attendance. */
    val appSounds: Boolean = true,
    val campus: Set<CampusGroup> = CampusGroup.entries.toSet(),
    /** "3 jam lagi" in place of "17.00". */
    val countdown: Boolean = false,
    val lock: Boolean = false,
    val showsGrades: Boolean = false,
    val privacy: Boolean = false,
    val ticksOnSikola: Boolean = false,
    val ownOnSikola: Boolean = false,
    val neosiaAuto: Boolean = false,
    val creditsAll: Int = 144,
    /** Null: a curriculum without MKPK. */
    val mkpkLoad: Int? = 20,
    val mkpkReminders: Boolean = true,
)
