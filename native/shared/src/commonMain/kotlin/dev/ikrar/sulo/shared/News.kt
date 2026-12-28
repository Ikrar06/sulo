package dev.ikrar.sulo.shared

/** What happened. Told from codes and moments, never from SIKOLA's translated words. */
public enum class NewsKind {
    MATERIAL, MATERIAL_CHANGED, RENAMED, HIDDEN, REMOVED,
    TASK, DUE, INSTRUCTIONS,

    /** The lecturer gave the work back, to be handed in again. */
    RETURNED,

    /** Someone of the group handed it in. Who it was is never said. */
    GROUP,
    GRADE, GRADE_CHANGED, COMMENT, ANNOUNCEMENT,
    ATTENDANCE,

    /** Recorded without points. Never "absent": leave may bring none either. */
    NO_POINTS,
    NEW_COURSE,

    /** From the campus calendar; [News.due] is the last day. */
    PERIOD_OPENS, PERIOD_CLOSES, PERIOD_MOVED,

    /** From NEOSIA, once the student's own visit there has shown it. */
    FINAL_GRADE, SCHEDULE, KRS_APPROVED,

    /** An activity in SIPAKAMASE got another status. */
    ACTIVITY,
    ACTIVITY_NEW, ACTIVITY_COMPANION, ACTIVITY_SCORED,

    /** A course passed through SIPAKAMASE is in NEOSIA now. */
    IN_NEOSIA,
    SULO, OTHER,
}

/** What can be chosen in the filter and switched off as a notification. The rest is only in the list. */
public enum class NewsCategory { GRADES, TASK_CHANGES, MATERIALS, FORUM, ATTENDANCE, CAMPUS }

/** One thing that happened, as facts: the sentence is made when it is shown, so a nickname given later counts too. */
public data class News(
    val id: String,
    val kind: NewsKind,
    val at: Long,
    /** The thing's own name, or the subject of a message. */
    val name: String,
    /** SIKOLA's name of the course. Empty: of no course. */
    val course: String = "",
    val taskId: String? = null,
    /** The deadline before and after. */
    val was: Long? = null,
    val due: Long? = null,
    val author: String = "",
    val body: String = "",
    val link: String = "",
    val seen: Boolean = false,
    /** A message from Sulo is only true for a while. */
    val until: Long? = null,
)

internal val FROM_NEOSIA = setOf(NewsKind.FINAL_GRADE, NewsKind.SCHEDULE, NewsKind.KRS_APPROVED)
internal val FROM_SIPAKAMASE =
    setOf(NewsKind.ACTIVITY, NewsKind.ACTIVITY_NEW, NewsKind.ACTIVITY_COMPANION, NewsKind.ACTIVITY_SCORED, NewsKind.IN_NEOSIA)

internal val NewsKind.category: NewsCategory?
    get() = when (this) {
        NewsKind.GRADE, NewsKind.GRADE_CHANGED, NewsKind.FINAL_GRADE, NewsKind.COMMENT -> NewsCategory.GRADES
        NewsKind.DUE, NewsKind.INSTRUCTIONS, NewsKind.RETURNED, NewsKind.GROUP -> NewsCategory.TASK_CHANGES
        NewsKind.MATERIAL, NewsKind.MATERIAL_CHANGED, NewsKind.TASK, NewsKind.NEW_COURSE -> NewsCategory.MATERIALS
        NewsKind.ANNOUNCEMENT -> NewsCategory.FORUM
        NewsKind.ATTENDANCE, NewsKind.NO_POINTS -> NewsCategory.ATTENDANCE
        NewsKind.PERIOD_OPENS, NewsKind.PERIOD_CLOSES, NewsKind.PERIOD_MOVED, NewsKind.SCHEDULE, NewsKind.KRS_APPROVED, in FROM_SIPAKAMASE -> NewsCategory.CAMPUS
        // Renamed, hidden, removed, Sulo's own and what is not known.
        else -> null
    }

/** Of the campus calendar, where only the day counts. */
internal val NewsKind.isPeriod: Boolean
    get() = this == NewsKind.PERIOD_OPENS || this == NewsKind.PERIOD_CLOSES || this == NewsKind.PERIOD_MOVED

internal val NewsKind.icon: TodayIcon
    get() = when (this) {
        NewsKind.GRADE, NewsKind.GRADE_CHANGED, NewsKind.FINAL_GRADE, NewsKind.COMMENT -> TodayIcon.GRADE
        NewsKind.DUE, NewsKind.PERIOD_OPENS, NewsKind.PERIOD_CLOSES, NewsKind.PERIOD_MOVED, NewsKind.SCHEDULE, NewsKind.KRS_APPROVED -> TodayIcon.CLOCK
        NewsKind.TASK, NewsKind.INSTRUCTIONS, NewsKind.RETURNED, NewsKind.GROUP -> TodayIcon.TASK
        in FROM_SIPAKAMASE -> TodayIcon.ACTIVITY
        NewsKind.MATERIAL, NewsKind.MATERIAL_CHANGED, NewsKind.NEW_COURSE, NewsKind.RENAMED, NewsKind.HIDDEN, NewsKind.REMOVED -> TodayIcon.MATERIAL
        NewsKind.ATTENDANCE, NewsKind.NO_POINTS -> TodayIcon.ATTENDANCE
        NewsKind.SULO -> TodayIcon.SULO
        else -> TodayIcon.NOTICE
    }

/** Tells SIKOLA that the student opened this one. Behind `write.notificationsRead.enabled`, and only after that tap. */
public fun interface NewsGate {
    public fun opened(id: String)
}
