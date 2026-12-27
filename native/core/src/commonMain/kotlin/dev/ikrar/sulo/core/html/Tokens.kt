package dev.ikrar.sulo.core.html

import dev.ikrar.sulo.core.text.isAsciiLetter
import dev.ikrar.sulo.core.text.isSpace
import dev.ikrar.sulo.core.text.isWordChar

internal class HtmlAttribute(val name: String, /** Null for an attribute without a value. */ val value: String?)

internal enum class TokenKind {
    TEXT,

    /** A comment or a declaration; nothing in it is ever read. */
    COMMENT,

    /** What is inside a script, style, textarea or title: it holds no markup. */
    RAW,
    OPEN,
    CLOSE,
}

/** [text] is the tag's name for OPEN and CLOSE, and the source for the others. */
internal class HtmlToken(
    val kind: TokenKind,
    val text: String,
    val attributes: List<HtmlAttribute> = emptyList(),
    val closesItself: Boolean = false,
    /** The tag around RAW text. */
    val owner: String = "",
)

private val RAW_TEXT = setOf("script", "style", "textarea", "title")

/** Never fails: markup it cannot read comes back as text. */
internal fun tokenizeHtml(html: String): List<HtmlToken> = HtmlScanner(html).run()

private class HtmlScanner(private val html: String) {
    private val tokens = mutableListOf<HtmlToken>()

    /** Everything before this is in [tokens]. */
    private var done = 0

    fun run(): List<HtmlToken> {
        var from = 0
        while (true) {
            val at = html.indexOf('<', from)
            if (at < 0) break
            val next = html.getOrNull(at + 1)
            when {
                html.startsWith("<!--", at) -> comment(at, "-->", at + 4)
                next == '!' || next == '?' -> comment(at, ">", at)
                next == '/' && isLetterAt(at + 2) -> close(at)
                isLetterAt(at + 1) -> if (!open(at)) break
                else -> {
                    // A lone "<" is text.
                    from = at + 1
                    continue
                }
            }
            from = done
        }
        textUntil(html.length)
        return tokens
    }

    private fun isLetterAt(index: Int): Boolean = html.getOrNull(index)?.let(::isAsciiLetter) == true

    private fun textUntil(end: Int) {
        if (end > done) tokens += HtmlToken(TokenKind.TEXT, html.substring(done, end))
        done = end
    }

    private fun comment(at: Int, end: String, searchFrom: Int) {
        textUntil(at)
        val found = html.indexOf(end, searchFrom)
        done = if (found < 0) html.length else found + end.length
        tokens += HtmlToken(TokenKind.COMMENT, html.substring(at, done))
    }

    private fun close(at: Int) {
        textUntil(at)
        val nameEnd = indexWhere(at + 2) { isSpace(it) || it == '>' || it == '/' }
        val end = html.indexOf('>', nameEnd)
        tokens += HtmlToken(TokenKind.CLOSE, html.substring(at + 2, nameEnd))
        done = if (end < 0) html.length else end + 1
    }

    private fun indexWhere(from: Int, test: (Char) -> Boolean): Int {
        var i = from
        while (i < html.length && !test(html[i])) i += 1
        return i
    }

    /** False when the tag never ends: then the rest of the page is text. */
    private fun open(at: Int): Boolean {
        val nameEnd = indexWhere(at + 1) { isSpace(it) || it == '/' || it == '>' }
        val name = html.substring(at + 1, nameEnd)
        val attributes = mutableListOf<HtmlAttribute>()
        var closesItself = false
        var i = nameEnd
        while (true) {
            i = indexWhere(i) { !isSpace(it) }
            val char = html.getOrNull(i) ?: return false
            when (char) {
                '>' -> break
                '/' -> {
                    closesItself = html.getOrNull(i + 1) == '>'
                    i += 1
                }
                '"', '\'', '<', '=' -> i += 1
                else -> i = attribute(i, attributes)
            }
        }
        textUntil(at)
        tokens += HtmlToken(TokenKind.OPEN, name, attributes, closesItself)
        done = i + 1
        val owner = name.lowercase()
        if (owner in RAW_TEXT && !closesItself) raw(owner)
        return true
    }

    private fun attribute(from: Int, into: MutableList<HtmlAttribute>): Int {
        val nameEnd = indexWhere(from) { isSpace(it) || it in "\"'<>/=" }
        val name = html.substring(from, nameEnd)
        val equals = indexWhere(nameEnd) { !isSpace(it) }
        if (html.getOrNull(equals) != '=') {
            into += HtmlAttribute(name, null)
            return nameEnd
        }
        val start = indexWhere(equals + 1) { !isSpace(it) }
        val quote = html.getOrNull(start)
        val quoteEnd = if (quote == '"' || quote == '\'') html.indexOf(quote, start + 1) else -1
        if (quoteEnd >= 0) {
            into += HtmlAttribute(name, html.substring(start + 1, quoteEnd))
            return quoteEnd + 1
        }
        val end = indexWhere(start) { isSpace(it) || it == '>' }
        into += HtmlAttribute(name, html.substring(start, end))
        return end
    }

    private fun raw(owner: String) {
        val end = endOfRaw(owner)
        if (end > done) tokens += HtmlToken(TokenKind.RAW, html.substring(done, end), owner = owner)
        done = end
    }

    private fun endOfRaw(owner: String): Int {
        var at = html.indexOf("</", done)
        while (at >= 0) {
            val after = at + 2 + owner.length
            val isOwner = html.regionMatches(at + 2, owner, 0, owner.length, ignoreCase = true)
            if (isOwner && html.getOrNull(after)?.let(::isWordChar) != true) return at
            at = html.indexOf("</", at + 2)
        }
        return html.length
    }
}
