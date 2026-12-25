package dev.ikrar.sulo.core.presensi

import dev.ikrar.sulo.core.html.Block
import dev.ikrar.sulo.core.html.blocks
import dev.ikrar.sulo.core.html.classOf
import dev.ikrar.sulo.core.html.decodeBasic
import dev.ikrar.sulo.core.html.hasWord
import dev.ikrar.sulo.core.html.numberAfter
import dev.ikrar.sulo.core.html.startsTag
import dev.ikrar.sulo.core.html.withoutTags
import dev.ikrar.sulo.core.net.isPlainNumber
import dev.ikrar.sulo.core.text.isSpace
import dev.ikrar.sulo.core.text.trimSpace
import dev.ikrar.sulo.core.time.zonedToUnix

// The student's view of SIKOLA's attendance. Columns are found by their classes, which are the same in every
// language. A page that is not recognized gives null, never an empty list.

private const val MAX_COUNT_DIGITS = 9

/** Every space character as " ", in the same place, so a pattern sees what JavaScript's \s sees. */
private fun plainSpaces(text: String): String = if (text.none(::isSpace)) text else text.map { if (isSpace(it)) ' ' else it }.joinToString("")

private val NUMBERED = Regex("&#(?:x([0-9a-fA-F]{1,6})|([0-9]{1,7}));")

/** The words of a cell; its line breaks stay. */
internal fun lines(html: String): String {
    val text = withoutTags(html) { tag -> if (isBreak(tag)) "\n" else " " }
    val decoded = NUMBERED.replace(decodeBasic(text)) { match ->
        val (hex, digits) = match.destructured
        characterOf(if (hex.isEmpty()) digits.toInt() else hex.toInt(16)) ?: match.value
    }
    return decoded.split('\n').joinToString("\n") { line -> line.split(' ', '\t').filter { it.isNotEmpty() }.joinToString(" ").trimSpace() }
        .split('\n').filterIndexed { index, line -> index == 0 || line.isNotEmpty() }.joinToString("\n").trimSpace()
}

private fun isBreak(tag: String): Boolean = tag.drop(1).dropLast(1).trimEnd('/').trimEnd(::isSpace).equals("br", ignoreCase = true)

private fun characterOf(code: Int): String? = when {
    code in 1..0xffff -> code.toChar().toString()
    code in 0x10000..0x10ffff -> (code - 0x10000).let { charArrayOf((0xd800 + (it shr 10)).toChar(), (0xdc00 + (it and 0x3ff)).toChar()).concatToString() }
    else -> null
}

private const val NUMBER = "([0-9]+(?:[.,][0-9]+)?)"
private val POINTS = Regex(" *$NUMBER */ *$NUMBER *")
private val PERCENT = Regex(" *$NUMBER *% *")

private fun decimal(text: String): Double = text.replace(',', '.').toDouble()

internal fun parsePoints(text: String): Points? =
    POINTS.matchEntire(plainSpaces(text))?.destructured?.let { (got, max) -> Points(decimal(got), decimal(max)) }

internal fun parsePercent(text: String): Double? = PERCENT.matchEntire(plainSpaces(text))?.let { decimal(it.groupValues[1]) }

/** "All courses": one row for each course with an attendance activity. */
internal fun parseRecap(html: String): List<RecapRow>? {
    if (!isClassSomewhere(html, "colsessionscompleted") || !isClassSomewhere(html, "colcourse")) return null
    return blocks(html, "tr").map { row -> blocks(row.inner, "td") }
        .filter { cells -> cells.of("averageattendance") == null && cells.of("colcourse") != null }
        .map { cells -> recapRow(cells) ?: return null }
}

private fun isClassSomewhere(html: String, word: String): Boolean {
    var at = html.indexOf(word)
    while (at >= 0) {
        val open = html.lastIndexOf('"', at)
        if (open >= 0 && html.startsWith("class=", open - 6) && classOf(html.substring(open - 6, minOf(html.length, at + MAX_CLASS)))?.let { hasWord(it, word) } == true) return true
        at = html.indexOf(word, at + 1)
    }
    return false
}

private const val MAX_CLASS = 2000

private fun List<Block>.of(column: String): String? = firstOrNull { cell -> classOf(cell.attributes)?.let { hasWord(it, column) } == true }?.inner

private fun recapRow(cells: List<Block>): RecapRow? {
    val taken = lines(cells.of("colsessionscompleted").orEmpty()).takeIf { isPlainNumber(it, MAX_COUNT_DIGITS) } ?: return null
    return RecapRow(
        courseId = numberAfter(cells.of("colcourse").orEmpty(), "course/view.php?id=") ?: return null,
        cmid = attendanceId(cells.of("colatt").orEmpty()) ?: return null,
        taken = taken.toInt(),
        points = parsePoints(lines(cells.of("colpointssessionscompleted").orEmpty())),
        percent = parsePercent(lines(cells.of("colpercentagesessionscompleted").orEmpty())),
    )
}

/** The id in a link to an attendance page, wherever it stands among the parameters. */
private fun attendanceId(cell: String): Long? {
    val page = "mod/attendance/view.php?"
    val query = cell.substringAfter(page, "").substringBefore('"')
    val later = numberAfter(query.replace(';', '&').replace('?', '&'), "&id=")
    return later ?: numberAfter("&$query", "&id=")
}

private val STATUS_WORDS = mapOf(
    AttendanceStatus.PRESENT to setOf("present", "hadir"),
    AttendanceStatus.LATE to setOf("late", "terlambat", "telat"),
    AttendanceStatus.EXCUSED to setOf("excused", "izin", "ijin", "sakit", "dispensasi"),
    AttendanceStatus.ABSENT to setOf("absent", "absen", "alpa", "alpha", "tidak hadir", "mangkir"),
)

internal fun statusOf(text: String): AttendanceStatus {
    val word = text.trimSpace().lowercase()
    return STATUS_WORDS.entries.firstOrNull { word in it.value }?.key ?: AttendanceStatus.UNKNOWN
}

/** One course's sessions. No table body, or an empty one, is an answer: nothing was held yet. */
internal fun parseSessions(html: String, timeZone: String): List<SessionRow>? {
    val table = blocks(html, "table").firstOrNull { hasWord(it.inner, "datecol") && hasWord(it.inner, "statuscol") }?.inner ?: return null
    val headers = openTags(table, "th").map { classOf(it).orEmpty() }
    fun column(name: String) = headers.indexOfFirst { hasWord(it, name) }
    val date = column("datecol")
    val status = column("statuscol")
    if (date < 0 || status < 0) return null
    val body = blocks(table, "tbody").firstOrNull() ?: return emptyList()
    if (classOf(body.attributes)?.let { hasWord(it, "empty") } == true) return emptyList()

    val rows = blocks(body.inner, "tr").map { row -> blocks(row.inner, "td").map { lines(it.inner) } }
    return rows.filter { it.size >= headers.size }.map { cells ->
        fun text(name: String) = column(name).let { if (it < 0) "" else cells[it] }
        val time = splitDateTime(cells[date])
        val day = dateKeyOf(time.date)
        val minute = startMinuteOf(time.time)
        SessionRow(
            dateText = time.date,
            timeText = time.time,
            at = if (day == null || minute == null) null else zonedToUnix(day, minute, timeZone),
            description = text("desccol"),
            status = statusOf(cells[status]),
            statusText = cells[status],
            points = parsePoints(text("pointscol")),
            remarks = text("remarkscol"),
        )
    }
}

/** What stands in every opening tag with this name. */
private fun openTags(html: String, name: String): List<String> = buildList {
    var at = html.indexOf('<')
    while (at >= 0) {
        val end = if (startsTag(html, at, name)) html.indexOf('>', at) else -1
        if (end >= 0) add(html.substring(at, end))
        at = html.indexOf('<', maxOf(at, end) + 1)
    }
}
