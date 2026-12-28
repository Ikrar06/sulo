package dev.ikrar.sulo.core.html

import dev.ikrar.sulo.core.text.collapseSpace

/** Tags after which a reader sees a new line. */
private val LINE_TAGS = listOf("br", "p", "div", "li", "tr", "h1", "h2", "h3", "h4", "h5", "h6", "blockquote")

/** What is inside these is never for reading. */
private val UNREAD = listOf("script", "style")

/** A written message as plain text: its paragraphs stay, everything else of the page goes. */
internal fun messageText(html: String): String {
    val shown = UNREAD.fold(html, ::withoutElement)
    val lines = withoutTags(shown.replace('\n', ' ').replace('\r', ' ')) { tag -> if (breaksLine(tag)) "\n" else "" }
    return lines.split('\n').map { decodeBasic(it).collapseSpace() }.filter { it.isNotEmpty() }.joinToString("\n")
}

private fun breaksLine(tag: String): Boolean {
    val at = if (tag.startsWith("</")) 1 else 0
    return LINE_TAGS.any { startsTag(tag, at, it) }
}

private fun withoutElement(html: String, name: String): String {
    var rest = html
    while (true) {
        val start = rest.indices.firstOrNull { rest[it] == '<' && startsTag(rest, it, name) } ?: return rest
        val end = rest.indexOf("</$name>", start, ignoreCase = true)
        // One that never closes hides the rest, as in a browser.
        rest = rest.take(start) + if (end < 0) "" else " " + rest.substring(end + name.length + 3)
    }
}
