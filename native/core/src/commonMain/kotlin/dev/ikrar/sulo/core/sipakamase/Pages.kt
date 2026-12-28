package dev.ikrar.sulo.core.sipakamase

import dev.ikrar.sulo.core.html.HtmlNode
import dev.ikrar.sulo.core.html.allText
import dev.ikrar.sulo.core.html.buildTree
import dev.ikrar.sulo.core.html.childElements
import dev.ikrar.sulo.core.html.elements
import dev.ikrar.sulo.core.html.firstLine
import dev.ikrar.sulo.core.html.hasClass
import dev.ikrar.sulo.core.html.ownText
import dev.ikrar.sulo.core.text.trimSpace

// Only what the MKPK card needs is read, and a page is read whole or not at all: when a heading differs, SIPAKAMASE
// changed and nothing is kept. Never read: grades, the names of companions, links and buttons.

public enum class ReadKind {
    OK,

    /** The page asks for a password: the session is gone. */
    LOGIN,

    /** The headings are not the known ones. */
    CHANGED,

    /** No useful answer. */
    FAILED,
}

/** [parts] holds the one page that was read, only for OK. */
internal class PageRead(val kind: ReadKind, val parts: SipakamaseParts = SipakamaseParts())

/** Thrown inside this file only. */
private class ChangedPage(val isMissing: Boolean) : Exception()

/** What is there reads differently. */
private fun changed(): Nothing = throw ChangedPage(isMissing = false)

/** What was looked for is not there at all, as on the login page. */
private fun missing(): Nothing = throw ChangedPage(isMissing = true)

internal fun readPage(fragment: Fragment, html: String): PageRead {
    val page = buildTree(html)
    return try {
        PageRead(ReadKind.OK, partOf(fragment, page))
    } catch (wrong: ChangedPage) {
        PageRead(if (wrong.isMissing && isLoginPage(page)) ReadKind.LOGIN else ReadKind.CHANGED)
    }
}

private fun partOf(fragment: Fragment, page: HtmlNode): SipakamaseParts = when (fragment) {
    Fragment.RUNNING -> SipakamaseParts(running = activities(page, RUNNING_HEADINGS, hasCompanionColumn = true))
    Fragment.HISTORY -> SipakamaseParts(history = activities(page, HISTORY_HEADINGS, hasCompanionColumn = false))
    Fragment.COURSES -> SipakamaseParts(courses = courseLists(page))
    Fragment.CLAIM -> SipakamaseParts(claim = claim(page))
    Fragment.CONVERSIONS -> SipakamaseParts(conversions = conversions(page))
}

internal fun isLoginPage(html: String): Boolean = isLoginPage(buildTree(html))

private fun isLoginPage(page: HtmlNode): Boolean = page.elements("input").any { it.attributes["type"].orEmpty().lowercase() == "password" }

/**
 * SIPAKAMASE's own form, by its field for the name. Only this one can say that a password is wrong: a Wi-Fi's sign-in
 * page wants a password too, and must not cost the student the stored one.
 */
internal fun isOwnLoginPage(html: String): Boolean {
    val page = buildTree(html)
    return isLoginPage(page) && page.elements("input").any { it.attributes["name"] == "username" || it.attributes["id"] == "username" }
}

private const val MAX_NAME = 160

private fun shortened(text: String): String = if (text.length > MAX_NAME) text.take(MAX_NAME - 1) + "…" else text

private fun isNothing(text: String): Boolean = text.isEmpty() || text == "-" || text == "–"

private val NUMBER = Regex("[0-9]+(?:\\.[0-9]+)?")

/** "0.58", "0,58" and "2". */
private fun creditsIn(text: String): Double? = text.trimSpace().replaceFirst(',', '.').takeIf(NUMBER::matches)?.toDouble()

/** The cells under the first row of headings that reads exactly [headings]; null without such a table. */
private fun rowsUnder(page: HtmlNode, headings: List<String>): List<List<HtmlNode>>? {
    val wanted = headings.map(::nameKey)
    for (table in page.elements("table")) {
        val rows = table.elements("tr")
        val head = rows.indexOfFirst { it.childElements("th").isNotEmpty() }
        if (head < 0 || rows[head].childElements("th").map { nameKey(it.allText()) } != wanted) continue
        val cells = rows.drop(head + 1).map { it.childElements("td") }.filter { it.isNotEmpty() }
        return if (cells.all { it.size == headings.size }) cells else changed()
    }
    return null
}

private val RUNNING_HEADINGS = listOf("Aksi", "#", "Semester", "Basis", "Kegiatan", "Nama Kegiatan", "Pendamping Kegiatan", "Nilai", "Status")
private val HISTORY_HEADINGS = RUNNING_HEADINGS - "Pendamping Kegiatan"

private val BASES = mapOf(
    "kompetisi" to ActivityBasis.COMPETITION,
    "kewirausahaan" to ActivityBasis.ENTREPRENEURSHIP,
    "keorganisasian" to ActivityBasis.ORGANISATION,
    "kepesertaan" to ActivityBasis.PARTICIPATION,
    "pengabdian masyarakat" to ActivityBasis.COMMUNITY_SERVICE,
    "magang / studi independen" to ActivityBasis.INTERNSHIP,
    "magang/studi independen" to ActivityBasis.INTERNSHIP,
    "pengembangan minat dan bakat pendukung" to ActivityBasis.TALENT,
    "pengembangan minat dan bakat" to ActivityBasis.TALENT,
    "publikasi ilmiah" to ActivityBasis.PUBLICATION,
    "kepesertaan kompetisi" to ActivityBasis.COMPETITION_PARTICIPATION,
)
private val STATUSES = mapOf("terencana" to ActivityStatus.PLANNED, "terlaksana" to ActivityStatus.DONE, "selesai" to ActivityStatus.FINISHED)

private fun activities(page: HtmlNode, headings: List<String>, hasCompanionColumn: Boolean): List<Activity> {
    val rows = rowsUnder(page, headings) ?: missing()
    return rows.map { cells ->
        val status = cells.last().firstLine()
        Activity(
            semester = cells[2].allText(),
            basis = BASES[nameKey(cells[3].allText())] ?: ActivityBasis.UNKNOWN,
            kind = shortened(cells[4].allText()),
            name = shortened(cells[5].firstLine()).ifEmpty { changed() },
            status = STATUSES[nameKey(status)] ?: ActivityStatus.UNKNOWN,
            statusText = shortened(status),
            hasCompanion = if (hasCompanionColumn) !isNothing(cells[6].allText()) else null,
            hasScore = !isNothing(cells[cells.size - 2].allText()),
        )
    }
}

private val PASSED_HEADINGS = listOf("#", "Kode", "Nama MK", "SKS", "Nilai", "Nilai Di Neosia")
private val PROGRAMMED_HEADINGS = listOf("#", "Kode", "Nama MK", "SKS", "Jenis MK")
private val NOT_IN_NEOSIA = setOf("belum", "belum dikirim", "tidak", "-")

/** A list that is empty may come without its table; then its title is still there. */
private fun claim(page: HtmlNode): Claim {
    val text = nameKey(page.allText())
    fun rows(headings: List<String>, title: String) = rowsUnder(page, headings) ?: if (title in text) emptyList() else missing()
    val passed = rows(PASSED_HEADINGS, "matakuliah mkpk/mbkm yang dilulusi")
    val programmed = rows(PROGRAMMED_HEADINGS, "matakuliah yang diprogramkan")
    return Claim(passed.map(::claimCourse), programmed.map(::programmedCourse))
}

private fun claimCourse(cells: List<HtmlNode>): ClaimCourse {
    val state = nameKey(cells[5].allText())
    return ClaimCourse(
        code = cells[1].allText().uppercase().ifEmpty { null },
        name = shortened(cells[2].allText()),
        credits = creditsIn(cells[3].allText()) ?: changed(),
        inNeosia = if (state == "sudah") true else if (state in NOT_IN_NEOSIA) false else null,
    )
}

private fun programmedCourse(cells: List<HtmlNode>): ProgrammedCourse {
    val kind = when (nameKey(cells[4].allText())) {
        "reguler" -> CourseKind.REGULAR
        "mkpk/mbkm" -> CourseKind.MKPK
        else -> CourseKind.UNKNOWN
    }
    return ProgrammedCourse(cells[1].allText().uppercase().ifEmpty { changed() }, kind)
}

/** The items beside the one that reads [title]; null without it. */
private fun itemsUnder(page: HtmlNode, title: String): List<HtmlNode>? {
    val head = page.elements("li").firstOrNull { nameKey(it.allText()) == nameKey(title) } ?: return null
    return head.parent?.childElements("li")?.filter { it !== head }
}

private fun courseLists(page: HtmlNode): CourseLists {
    val passed = itemsUnder(page, "Daftar MK yang dilulusi.") ?: missing()
    val notPassed = itemsUnder(page, "Daftar MK yang belum dilulusi.").orEmpty()
    return CourseLists(passed.map(::collectedCourse), notPassed.map(::collectedCourse))
}

/** "Manajemen Kegiatan (2)" */
private val NAME_AND_CREDITS = Regex("^(.*?) ?\\(([0-9]{1,2})\\)$")

private fun collectedCourse(item: HtmlNode): CollectedCourse {
    val (name, credits) = NAME_AND_CREDITS.find(item.ownText())?.destructured ?: changed()
    // The second badge is the grade.
    val collected = item.elements("span").firstOrNull { it.hasClass("badge") }?.let { creditsIn(it.allText()) } ?: changed()
    return CollectedCourse(shortened(name), credits.toDouble(), collected)
}

private val OPEN_CREDITS = Regex("SKS yang belum dikonversi ?:? ?([0-9.,]+) ?dari ?([0-9.,]+)", RegexOption.IGNORE_CASE)

private fun conversions(page: HtmlNode): List<Conversion> {
    val items = page.elements("li").filter { item -> item.childElements("small").firstOrNull()?.let { nameKey(it.allText()) } == "kegiatan" }
    if (items.isEmpty() && "matakuliah mkpk yang direkognisi" !in nameKey(page.allText())) missing()
    return items.map { item ->
        val name = item.childElements("small").getOrNull(1)?.allText().orEmpty().ifEmpty { changed() }
        val (open, all) = item.childElements("h5").firstOrNull()?.let { OPEN_CREDITS.find(it.allText()) }?.destructured ?: changed()
        Conversion(shortened(name), creditsIn(all) ?: changed(), creditsIn(open) ?: changed())
    }
}
