package dev.ikrar.sulo.core.html

import dev.ikrar.sulo.core.text.collapseSpace

/** Words for screen readers only ("Grade: ", "Overridden"), not part of the value. */
private val HIDDEN_CLASSES = listOf("sr-only", "visually-hidden", "accesshide")

/** Moodle's few entities, one after the other, so "&amp;lt;" becomes "<" as in 1.2.0. */
internal fun decodeBasic(text: String): String {
    if ('&' !in text) return text
    return text.replace("&nbsp;", " ").replace("&#160;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&#39;", "'").replace("&#039;", "'").replace("&apos;", "'")
}

/** The words a reader sees in a cell, one space apart. */
internal fun cellText(html: String): String = decodeBasic(withoutTags(withoutHidden(html)) { " " }).collapseSpace()

private fun withoutHidden(html: String): String {
    var rest = html
    while (true) {
        val start = HIDDEN_CLASSES.flatMap { word -> listOf(indexOfTag(rest, "span", word), indexOfTag(rest, "div", word)) }.filter { it >= 0 }.minOrNull() ?: return rest
        val name = if (rest.startsWith("div", start + 1, ignoreCase = true)) "div" else "span"
        val end = rest.indexOf("</$name>", rest.indexOf('>', start), ignoreCase = true)
        if (end < 0) return rest
        rest = rest.substring(0, start) + " " + rest.substring(end + name.length + 3)
    }
}
