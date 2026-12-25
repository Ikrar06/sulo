package dev.ikrar.sulo.shared

public enum class NewsShow { LOADING, LIST, NONE_YET, NO_MATCH }

/** Where a tap leads. [NOTHING]: what it was about is gone, so the row is no button. */
public enum class NewsOpens {
    TASK, COURSE, ARTICLE, LINK, CALENDAR, STUDY, NOTHING;

    /** On a tablet it stands beside the list; the others lead somewhere else. */
    public val beside: Boolean get() = this == TASK || this == COURSE || this == ARTICLE
}

public data class NewsRow(
    val id: String,
    val icon: TodayIcon,
    val title: String,
    val line: String,
    val unread: Boolean,
    val opens: NewsOpens,
    /** A task's or a course's id, a link, or a day of the calendar. */
    val target: String = "",
    /** Which part of the course's page. */
    val tab: CourseTab = CourseTab.MATERIALS,
)

public data class NewsSection(val title: String, val rows: List<NewsRow>)

public data class NewsCourse(val id: String, val name: String)

/** One kind that may be sent as a notification. */
public data class NewsNotice(val category: NewsCategory, val title: String, val hint: String, val on: Boolean)

/** An announcement or a message from Sulo, read here. */
public data class NewsArticle(val title: String, val author: String, val line: String, val body: String, val link: String)

public data class NewsState(
    val shows: NewsShow = NewsShow.LOADING,
    /** "3 baru, diperbarui 5 menit lalu" */
    val count: String = "",
    val unread: Boolean = false,
    val sections: List<NewsSection> = emptyList(),
    /** Null: every kind. */
    val category: NewsCategory? = null,
    val categoryLabel: String = NewsTexts.ALL_KINDS,
    val courseId: String? = null,
    val courseLabel: String = NewsTexts.ALL_COURSES,
    /** With one course there is nothing to choose. */
    val courses: List<NewsCourse> = emptyList(),
    /** "Belum ada kabar nilai dari Statistika." */
    val noMatch: String = "",
    val notices: List<NewsNotice> = emptyList(),
    val refreshing: Boolean = false,
    /** "Ditandai dibaca", for a few seconds. */
    val notice: String = "",
    val canUndo: Boolean = false,
)

/** Bar widths while loading, as drawn. */
public data class NewsBone(val title: Int, val line: Int, val dot: Boolean = false)

public object NewsSkeleton {
    public val groups: List<List<NewsBone>> = listOf(
        listOf(NewsBone(176, 178, true), NewsBone(192, 156, true), NewsBone(173, 144, true)),
        listOf(NewsBone(218, 253), NewsBone(207, 236), NewsBone(197, 111)),
        listOf(NewsBone(156, 106)),
    )
}
