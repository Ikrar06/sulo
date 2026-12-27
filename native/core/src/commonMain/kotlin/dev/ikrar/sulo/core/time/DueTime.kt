package dev.ikrar.sulo.core.time

private const val MINUTE = 60L
private const val HOUR = 3600L
private const val DAY = 86_400L

// The apps write their own sentences. The core only decides which kind of sentence it is and the numbers in it.

public enum class AmountUnit { MINUTES, HOURS, DAYS }

public data class Amount(val unit: AmountUnit, val count: Int)

/** A date and clock in the user's zone. [weekday] is 1 for Monday to 7 for Sunday. */
public data class LocalMoment(
    val year: Int,
    val month: Int,
    val day: Int,
    val weekday: Int,
    val hour: Int,
    val minute: Int,
)

public fun localMoment(at: Long, timeZone: String): LocalMoment {
    val parts = localParts(at, timeZone)
    val date = parseDateKey(parts.dateKey)
    // 1 January 1970 was a Thursday.
    val weekday = (date.toEpochDays() + 3).mod(7) + 1
    val clock = wallClock(parts.minuteOfDay)
    return LocalMoment(date.year, date.month.ordinal + 1, date.day, weekday, clock.hour, clock.minute)
}

/**
 * The full due date. A deadline at exactly 00.00 belongs to the night before, so [midnightOfWeekday] names that
 * day ("Selasa tengah malam"); it is null at any other time.
 */
public data class DueDate(val moment: LocalMoment, val midnightOfWeekday: Int?)

public fun dueDate(at: Long, timeZone: String): DueDate {
    val moment = localMoment(at, timeZone)
    val midnight = moment.hour == 0 && moment.minute == 0
    return DueDate(moment, if (midnight) localMoment(at - MINUTE, timeZone).weekday else null)
}

public enum class RemainingKind {
    /** Past due, by [Remaining.amount]. */
    LATE,

    /** Still [Remaining.amount] to go. */
    LEFT,

    /** Due tomorrow, at the clock in [Remaining.due]. */
    TOMORROW,

    /** A week or more away: show the date in [Remaining.due]. */
    DATE,
}

/** How far a deadline is. [amount] is null for TOMORROW and DATE. */
public data class Remaining(val kind: RemainingKind, val amount: Amount?, val due: LocalMoment)

private fun late(dueAt: Long, now: Long, timeZone: String): Remaining {
    val late = now - dueAt
    val days = -calendarDaysBetween(now, dueAt, timeZone)
    val amount = when {
        late < HOUR -> minutes(late)
        days < 1 -> Amount(AmountUnit.HOURS, (late / HOUR).toInt())
        else -> Amount(AmountUnit.DAYS, days)
    }
    return Remaining(RemainingKind.LATE, amount, localMoment(dueAt, timeZone))
}

/** Never "0 minutes": anything under a minute counts as one. */
private fun minutes(seconds: Long) = Amount(AmountUnit.MINUTES, maxOf(1, (seconds / MINUTE).toInt()))

/** The short form: "45 menit", "6 jam", "besok 23.59", "4 hari", "12 Des". */
public fun remaining(dueAt: Long, now: Long, timeZone: String): Remaining {
    val diff = dueAt - now
    if (diff < 0) return late(dueAt, now, timeZone)
    val days = calendarDaysBetween(now, dueAt, timeZone)
    val due = localMoment(dueAt, timeZone)
    return when {
        days == 0 && diff < HOUR -> Remaining(RemainingKind.LEFT, minutes(diff), due)
        days == 0 -> Remaining(RemainingKind.LEFT, Amount(AmountUnit.HOURS, (diff / HOUR).toInt()), due)
        days == 1 -> Remaining(RemainingKind.TOMORROW, null, due)
        days < 7 -> Remaining(RemainingKind.LEFT, Amount(AmountUnit.DAYS, days), due)
        else -> Remaining(RemainingKind.DATE, null, due)
    }
}

/** The time left as a duration, always LATE or LEFT: "45 menit lagi", "5 jam lagi", "3 hari lagi". */
public fun timeLeft(dueAt: Long, now: Long, timeZone: String): Remaining {
    val diff = dueAt - now
    if (diff < 0) return late(dueAt, now, timeZone)
    val amount = when {
        diff < HOUR -> minutes(diff)
        diff < DAY -> Amount(AmountUnit.HOURS, (diff / HOUR).toInt())
        else -> Amount(AmountUnit.DAYS, maxOf(1, calendarDaysBetween(now, dueAt, timeZone)))
    }
    return Remaining(RemainingKind.LEFT, amount, localMoment(dueAt, timeZone))
}

public enum class DueDayKind { TODAY, TOMORROW, WEEKDAY, DATE }

/** The due day and clock: "hari ini 23.59", "besok 08.00", "Kamis 23.59", or the date from a week on and in the past. */
public data class DueDay(val kind: DueDayKind, val due: LocalMoment)

public fun dueDay(dueAt: Long, now: Long, timeZone: String): DueDay {
    val kind = when (calendarDaysBetween(now, dueAt, timeZone)) {
        0 -> DueDayKind.TODAY
        1 -> DueDayKind.TOMORROW
        in 2..6 -> DueDayKind.WEEKDAY
        else -> DueDayKind.DATE
    }
    return DueDay(kind, localMoment(dueAt, timeZone))
}

/** How long ago something happened; null means "just now", also for a time in the future. */
public fun ago(at: Long, now: Long): Amount? {
    val diff = maxOf(0, now - at)
    return when {
        diff < MINUTE -> null
        diff < HOUR -> Amount(AmountUnit.MINUTES, (diff / MINUTE).toInt())
        diff < DAY -> Amount(AmountUnit.HOURS, (diff / HOUR).toInt())
        else -> Amount(AmountUnit.DAYS, (diff / DAY).toInt())
    }
}

/** How the user wants due times written. */
public enum class DueFormat { BOTH, REMAINING, CLOCK, COUNTDOWN }

/**
 * A task row's right side. The first line is [countdown] when it is set, else [left] when it is set, with the full
 * date on the second line; when both are null the full date stands alone.
 */
public data class DueLines(val countdown: Countdown?, val left: Remaining?, val full: DueDate)

public fun dueLines(dueAt: Long, now: Long, timeZone: String, format: DueFormat): DueLines {
    val full = dueDate(dueAt, timeZone)
    if (format == DueFormat.CLOCK) return DueLines(null, null, full)
    val clock = if (format == DueFormat.COUNTDOWN) countdown((dueAt - now) * 1000) else null
    return DueLines(clock, if (clock == null) timeLeft(dueAt, now, timeZone) else null, full)
}
