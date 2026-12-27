package dev.ikrar.sulo.core.html

import dev.ikrar.sulo.core.text.isWordChar

// Tables read from the text of a page, without a tree: a cell is found by its class, whatever is around it. The
// steps are written out, because long lazy patterns are slow and can run out of stack on the iPhone.

/** One element: what stands in its opening tag, and what is inside. */
internal class Block(val name: String, val attributes: String, val inner: String)

/** Elements with one of [names], one after the other. An element ends at the first closing tag of its own name. */
internal fun blocks(html: String, vararg names: String): List<Block> = buildList {
    var from = 0
    while (true) {
        val block = nextBlock(html, from, names) ?: break
        add(block.first)
        from = block.second
    }
}

private fun nextBlock(html: String, from: Int, names: Array<out String>): Pair<Block, Int>? {
    var at = html.indexOf('<', from)
    while (at >= 0) {
        val name = names.firstOrNull { startsTag(html, at, it) }
        if (name != null) {
            val tagEnd = html.indexOf('>', at)
            if (tagEnd < 0) return null
            val end = html.indexOf("</$name>", tagEnd + 1, ignoreCase = true)
            if (end >= 0) return Block(name, html.substring(at + 1 + name.length, tagEnd), html.substring(tagEnd + 1, end)) to end + name.length + 3
        }
        at = html.indexOf('<', at + 1)
    }
    return null
}

internal fun startsTag(html: String, at: Int, name: String): Boolean {
    if (!html.startsWith(name, at + 1, ignoreCase = true)) return false
    return html.getOrNull(at + 1 + name.length)?.let(::isWordChar) != true
}

/** The word stands on its own: "column-grade" also inside "column-grade-x", but not inside "column-grades". */
internal fun hasWord(text: String, word: String, ignoreCase: Boolean = false): Boolean {
    var at = text.indexOf(word, ignoreCase = ignoreCase)
    while (at >= 0) {
        val isFree = text.getOrNull(at - 1)?.let(::isWordChar) != true && text.getOrNull(at + word.length)?.let(::isWordChar) != true
        if (isFree) return true
        at = text.indexOf(word, at + 1, ignoreCase)
    }
    return false
}

private const val CLASS = "class=\""

/** The words in a class attribute, or null without one. */
internal fun classOf(attributes: String): String? {
    val start = attributes.indexOf(CLASS, ignoreCase = true)
    val end = if (start < 0) -1 else attributes.indexOf('"', start + CLASS.length)
    return if (end < 0) null else attributes.substring(start + CLASS.length, end)
}

internal fun hasClassWord(attributes: String, word: String): Boolean = classOf(attributes)?.let { hasWord(it, word, ignoreCase = true) } == true

/** Where the first tag with this name and class begins, or -1. */
internal fun indexOfTag(html: String, name: String, classWord: String): Int {
    var at = html.indexOf('<')
    while (at >= 0) {
        val end = if (startsTag(html, at, name)) html.indexOf('>', at) else -1
        if (end >= 0 && hasClassWord(html.substring(at, end), classWord)) return at
        at = html.indexOf('<', at + 1)
    }
    return -1
}

/** Every tag as [replacement]; a "<" that never closes stays. */
internal fun withoutTags(html: String, replacement: (tag: String) -> String): String = buildString {
    var from = 0
    while (true) {
        val start = html.indexOf('<', from)
        val end = if (start < 0) -1 else html.indexOf('>', start)
        if (end < 0) break
        append(html, from, start).append(replacement(html.substring(start, end + 1)))
        from = end + 1
    }
    append(html, from, html.length)
}

/** The first number written right after [marker], such as the id in a link; null when none is. */
internal fun numberAfter(text: String, marker: String, maxDigits: Int = 15): Long? {
    var at = text.indexOf(marker)
    while (at >= 0) {
        val digits = text.substring(at + marker.length).takeWhile { it in '0'..'9' }
        if (digits.isNotEmpty()) return digits.takeIf { it.length <= maxDigits }?.toLong()
        at = text.indexOf(marker, at + 1)
    }
    return null
}
