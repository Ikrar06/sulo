package dev.ikrar.sulo.core.html

import dev.ikrar.sulo.core.text.isSpace
import dev.ikrar.sulo.core.text.isWordChar

private const val MAX_ID_DIGITS = 15

/**
 * The account a page answers for, so a page of another account is never stored. Only the number is read. Three places
 * can hold it; the first that gives any id decides, and two different ids there mean "do not guess".
 */
internal fun pageUserId(html: String): Long? {
    // The page's own content may show other people.
    val outside = html.substringBefore("id=\"region-main\"")
    val sources = listOf({ dataUserIds(outside) }, { configIds(html) }, { idsAfter(outside, "/user/profile.php?id=") })
    return sources.map { it().toSet() }.firstOrNull { it.isNotEmpty() }?.singleOrNull()
}

private fun idsAfter(text: String, marker: String): List<Long> = buildList {
    var at = text.indexOf(marker)
    while (at >= 0) {
        idAt(text, at + marker.length)?.let(::add)
        at = text.indexOf(marker, at + marker.length)
    }
}

private fun idAt(text: String, at: Int): Long? {
    var end = at
    while (end < text.length && text[end] in '0'..'9') end += 1
    return text.substring(at, end).takeIf { it.length in 1..MAX_ID_DIGITS }?.toLong()?.takeIf { it > 0 }
}

private fun dataUserIds(text: String): List<Long> = buildList {
    val marker = "data-userid=\""
    var at = text.indexOf(marker)
    while (at >= 0) {
        val digits = text.substring(at + marker.length).takeWhile { it in '0'..'9' }
        val isWhole = text.getOrNull(at - 1)?.let(::isWordChar) != true && text.getOrNull(at + marker.length + digits.length) == '"'
        if (isWhole) idAt(text, at + marker.length)?.let(::add)
        at = text.indexOf(marker, at + marker.length)
    }
}

/** Moodle's own page settings: M.cfg = {..., "userId": 123, ...}. */
private fun configIds(html: String): List<Long> = blocks(html, "script").flatMap { script ->
    val text = script.inner
    generateSequence(text.indexOf("M.cfg")) { text.indexOf("M.cfg", it + 1) }.takeWhile { it >= 0 }.mapNotNull { configId(text, it + 5) }
}

private fun configId(text: String, after: Int): Long? {
    val open = skip(text, skip(text, after, '=') ?: return null, '{') ?: return null
    val end = text.indexOf('}', open).let { if (it < 0) text.length else it }
    val name = "\"userId\""
    var at = text.indexOf(name, open)
    while (at in 0 until end) {
        val value = skip(text, at + name.length, ':')?.let { skipSpaces(text, it) }
        if (value != null && text.getOrNull(value)?.let { it in '0'..'9' } == true) return idAt(text, value)
        at = text.indexOf(name, at + 1)
    }
    return null
}

private fun skipSpaces(text: String, from: Int): Int {
    var at = from
    while (at < text.length && isSpace(text[at])) at += 1
    return at
}

/** The place after [char], when only spaces come before it. */
private fun skip(text: String, from: Int, char: Char): Int? = skipSpaces(text, from).takeIf { text.getOrNull(it) == char }?.plus(1)
