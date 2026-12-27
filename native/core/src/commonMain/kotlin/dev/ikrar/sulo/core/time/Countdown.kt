package dev.ikrar.sulo.core.time

/** Days are shown only from one day on; hours, minutes and seconds always have two digits. */
public data class Countdown(val days: Int, val hours: Int, val minutes: Int, val seconds: Int)

/** Null once the deadline has passed: there is never a negative clock. */
public fun countdown(msLeft: Long): Countdown? {
    if (msLeft < 0) return null
    val total = msLeft / 1000
    val rest = (total % 86_400).toInt()
    return Countdown((total / 86_400).toInt(), rest / 3600, rest % 3600 / 60, rest % 60)
}

/**
 * The countdown as it is read aloud, once a minute: the largest unit and the next one when it is not zero.
 * Empty means under a minute; null means past the deadline.
 */
public fun spokenCountdown(msLeft: Long): List<Amount>? {
    val left = countdown(msLeft) ?: return null
    val amounts = when {
        left.days > 0 -> listOf(Amount(AmountUnit.DAYS, left.days), Amount(AmountUnit.HOURS, left.hours))
        left.hours > 0 -> listOf(Amount(AmountUnit.HOURS, left.hours), Amount(AmountUnit.MINUTES, left.minutes))
        else -> listOf(Amount(AmountUnit.MINUTES, left.minutes))
    }
    return amounts.filter { it.count > 0 }
}
