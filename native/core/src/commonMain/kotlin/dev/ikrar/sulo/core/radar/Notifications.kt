package dev.ikrar.sulo.core.radar

import dev.ikrar.sulo.core.json.asInteger
import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.json.parseJson
import dev.ikrar.sulo.core.model.Change
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.model.KeptNotification
import dev.ikrar.sulo.core.moodle.PopupNotification
import dev.ikrar.sulo.core.net.Address
import dev.ikrar.sulo.core.net.isPlainNumber

private val KEPT_PARAMETERS = listOf("id", "d", "f", "p")
private const val MAX_ID_DIGITS = 15

/** By component and event type, never by the subject, which is translated. A pair that is not here is "other". */
internal fun kindOf(component: String, eventType: String): ChangeKind = when {
    component == "mod_assign" && eventType == "assign_notification" -> ChangeKind.GRADE_FEEDBACK
    component == "gradingform" && eventType == "gradingform_notification" -> ChangeKind.GRADE_FEEDBACK
    component == "mod_quiz" && eventType == "attempt_grading_complete" -> ChangeKind.GRADE_FEEDBACK
    component == "moodle" && eventType == "gradenotifications" -> ChangeKind.GRADE_FEEDBACK
    component == "mod_forum" -> ChangeKind.FORUM
    else -> ChangeKind.OTHER_NOTIFICATION
}

private fun isKnownPage(path: String): Boolean {
    if (path == "/mod/forum/discuss.php" || path == "/course/view.php") return true
    return isPageOf(path, "/mod/", "/view.php") || isPageOf(path, "/grade/report/", "/index.php")
}

private fun isPageOf(path: String, start: String, end: String): Boolean {
    if (!path.startsWith(start) || !path.endsWith(end) || path.length <= start.length + end.length) return false
    return path.substring(start.length, path.length - end.length).all { it in 'a'..'z' }
}

/** The page a notification points to, rebuilt from what Sulo knows: SIKOLA, a known page, ids and nothing else. */
internal fun cleanContextUrl(raw: String?, origin: String): String? {
    val address = Address.parse(raw ?: return null) ?: return null
    if (address.origin != origin || !isKnownPage(address.path)) return null
    val query = KEPT_PARAMETERS.mapNotNull { name ->
        address.parameter(name)?.takeIf { isPlainNumber(it, Int.MAX_VALUE) }?.let { "$name=$it" }
    }
    val post = address.fragment.takeIf { it.startsWith('p') && isPlainNumber(it.drop(1), Int.MAX_VALUE) }
    return origin + address.path + (if (query.isEmpty()) "" else query.joinToString("&", "?")) + if (post == null) "" else "#$post"
}

/** The course named in the notification's own data, which is not kept. */
internal fun courseIdOf(customData: String?): Long? {
    val value = customData?.let(::parseJson).asObject()?.get("courseid")
    val id = value.asInteger() ?: value.asText()?.takeIf { isPlainNumber(it, MAX_ID_DIGITS) }?.toLong()
    return id?.takeIf { it > 0 }
}

internal class NotificationScan(val changes: List<Change>, /** The highest id seen so far. */ val lastId: Long)

/** Only what is newer than [lastId]. Without one this is the first look: it sets the id and says nothing. */
internal fun scanNotifications(found: List<PopupNotification>, lastId: Long?, origin: String): NotificationScan {
    val highest = maxOf(found.maxOfOrNull { it.id } ?: 0, lastId ?: 0)
    if (lastId == null) return NotificationScan(emptyList(), highest)
    val changes = found.filter { it.id > lastId }.sortedBy { it.id }.map {
        val kept = KeptNotification(it.id, it.subject, it.component, it.eventType, it.createdAt, it.isRead, cleanContextUrl(it.contextUrl, origin))
        Change(kindOf(it.component, it.eventType), courseIdOf(it.customData), notification = kept)
    }
    return NotificationScan(changes, highest)
}
