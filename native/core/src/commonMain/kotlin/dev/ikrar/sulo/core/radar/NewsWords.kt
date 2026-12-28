package dev.ikrar.sulo.core.radar

import dev.ikrar.sulo.core.model.Change
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.net.roundHalfUp
import dev.ikrar.sulo.core.time.Amount
import dev.ikrar.sulo.core.time.AmountUnit
import dev.ikrar.sulo.core.time.calendarDaysBetween
import kotlin.math.abs

private const val HOUR = 3600L

public enum class DueShiftKind { SET, REMOVED, LATER, EARLIER }

/** "Diundur 3 hari", "dimajukan 5 jam". [amount] is null when a due time was set or removed. */
public data class DueShift(val kind: DueShiftKind, val amount: Amount? = null)

public fun dueShift(from: Long?, to: Long?, timeZone: String): DueShift {
    if (to == null) return DueShift(DueShiftKind.REMOVED)
    if (from == null) return DueShift(DueShiftKind.SET)
    val moved = abs(to - from)
    val days = abs(calendarDaysBetween(from, to, timeZone))
    val amount = when {
        moved >= 12 * HOUR && days >= 1 -> Amount(AmountUnit.DAYS, days)
        moved >= HOUR -> Amount(AmountUnit.HOURS, roundHalfUp(moved / 3600.0).toInt())
        else -> Amount(AmountUnit.MINUTES, maxOf(1, roundHalfUp(moved / 60.0).toInt()))
    }
    return DueShift(if (to > from) DueShiftKind.LATER else DueShiftKind.EARLIER, amount)
}

/** Where a tap on a piece of news goes; null when there is no page to open. */
public fun changeUrl(change: Change): String? = when (change.kind) {
    ChangeKind.ADDED, ChangeKind.SHOWN, ChangeKind.RENAMED, ChangeKind.TASK_TEXT,
    ChangeKind.GRADE, ChangeKind.GRADE_CHANGED, ChangeKind.COMMENT, ChangeKind.RETURNED, ChangeKind.GROUP_HANDED_IN, ChangeKind.ANNOUNCEMENT -> change.url
    ChangeKind.TASK_ADDED, ChangeKind.DUE_CHANGED -> change.url?.ifEmpty { null }
    ChangeKind.GRADE_FEEDBACK, ChangeKind.FORUM, ChangeKind.OTHER_NOTIFICATION -> change.notification?.contexturl
    ChangeKind.REMOVED, ChangeKind.HIDDEN, ChangeKind.NEOSIA_GRADE, ChangeKind.NO_POINTS, ChangeKind.CALENDAR_MOVED,
    ChangeKind.SCHEDULE_CHANGED, ChangeKind.KRS_APPROVED, ChangeKind.ACTIVITY_STATUS,
    ChangeKind.ACTIVITY_NEW, ChangeKind.ACTIVITY_COMPANION, ChangeKind.ACTIVITY_SCORED, ChangeKind.COURSE_IN_NEOSIA -> null
}
