package dev.ikrar.sulo.core.time

// Writes the core's kinds and numbers the way the recorder in core-vectors-time.test.ts did. Test only: the apps
// have their own words.

private val monthsId = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")
private val monthsEn = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
private val daysId = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")
private val daysEn = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

fun two(n: Int): String = n.toString().padStart(2, '0')
fun clockId(hour: Int, minute: Int): String = "${two(hour)}.${two(minute)}"
fun clockEn(hour: Int, minute: Int): String = "${(hour + 11) % 12 + 1}:${two(minute)} ${if (hour < 12) "AM" else "PM"}"

private fun LocalMoment.clock() = clockId(hour, minute)
private fun LocalMoment.shortDate() = "$day ${monthsId[month - 1]}"

fun Amount.words(): String = "${unit.name.lowercase()}:$count"

fun DueDate.wordsId(): String = with(moment) {
    val eve = midnightOfWeekday?.let { " (${daysId[it - 1]} tengah malam)" }.orEmpty()
    "${daysId[weekday - 1].take(3)}, $day ${monthsId[month - 1]}, ${clock()}$eve"
}

fun DueDate.wordsEn(): String = with(moment) {
    val eve = midnightOfWeekday?.let { " (${daysEn[it - 1]} midnight)" }.orEmpty()
    "${daysEn[weekday - 1].take(3)}, $day ${monthsEn[month - 1]}, ${clockEn(hour, minute)}$eve"
}

/** The short form has no word around the time left; [timeLeft] does. */
fun Remaining.words(aroundLeft: Boolean): String = when (kind) {
    RemainingKind.LATE -> "late(${amount!!.words()})"
    RemainingKind.LEFT -> if (aroundLeft) "left(${amount!!.words()})" else amount!!.words()
    RemainingKind.TOMORROW -> "tomorrow(${due.clock()})"
    RemainingKind.DATE -> due.shortDate()
}

fun DueDay.words(): String = when (kind) {
    DueDayKind.TODAY -> "today(${due.clock()})"
    DueDayKind.TOMORROW -> "tomorrow(${due.clock()})"
    DueDayKind.WEEKDAY -> "${daysId[due.weekday - 1]} ${due.clock()}"
    DueDayKind.DATE -> "${due.shortDate()} ${due.clock()}"
}

fun Countdown.words(day: String): String =
    (if (days > 0) "$days$day " else "") + "${two(hours)}:${two(minutes)}:${two(seconds)}"

fun spokenId(amounts: List<Amount>): String {
    val names = mapOf(AmountUnit.DAYS to "hari", AmountUnit.HOURS to "jam", AmountUnit.MINUTES to "menit")
    return "sisa " + amounts.joinToString(" ") { "${it.count} ${names[it.unit]}" }.ifEmpty { "kurang dari 1 menit" }
}

fun spokenEn(amounts: List<Amount>): String {
    val names = mapOf(AmountUnit.DAYS to "day", AmountUnit.HOURS to "hour", AmountUnit.MINUTES to "minute")
    return amounts.joinToString(" ") { "${it.count} ${names[it.unit]}${if (it.count == 1) "" else "s"}" }.ifEmpty { "under a minute" } + " left"
}
