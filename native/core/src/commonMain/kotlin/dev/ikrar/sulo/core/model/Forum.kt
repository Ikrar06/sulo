package dev.ikrar.sulo.core.model

import kotlinx.serialization.Serializable

private const val ANNOUNCEMENTS = "news"

/** How a lecturer set up a forum. Never what anybody wrote in it. */
@Serializable
public data class ForumSetup(
    val forumId: Long,
    val cmId: Long,
    val courseId: Long,
    val name: String,
    /** Moodle's code: "news" is the course's announcements. */
    val type: String,
    val dueAt: Long? = null,
    val isGraded: Boolean = false,
    /** Completing it asks for something written. */
    val asksForPosts: Boolean = false,
    /** SIKOLA counts it as completed. */
    val isComplete: Boolean = false,
) {
    val isAnnouncements: Boolean get() = type == ANNOUNCEMENTS

    /** A forum is only a task when the lecturer's own settings say so; it is never guessed from its name. */
    val isTask: Boolean get() = !isAnnouncements && (dueAt != null || isGraded || asksForPosts)

    /** Completing a forum often takes no more than opening it: then it proves nothing. */
    val isAnswered: Boolean get() = isComplete && asksForPosts
}
