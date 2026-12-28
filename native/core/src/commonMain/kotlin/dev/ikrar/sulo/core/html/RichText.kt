package dev.ikrar.sulo.core.html

import dev.ikrar.sulo.core.text.isSpace
import kotlinx.serialization.Serializable

/** A piece of a paragraph; with [href], a link the lecturer put there. */
@Serializable
public data class TextRun(val text: String, val href: String? = null)

private val BLOCK_TAGS = setOf(
    "p", "div", "li", "ul", "ol", "h1", "h2", "h3", "h4", "h5", "h6", "table", "tr", "section", "blockquote", "pre", "dl", "dt", "dd", "hr",
)

/** Words only a screen reader is told. */
private val UNSHOWN = listOf("sr-only", "visually-hidden", "accesshide")

/** Written text as paragraphs of runs, a list's line each. [linkOf] null: the link's words stay, the link goes. */
internal fun paragraphsOf(html: String, linkOf: (href: String?) -> String?): List<List<TextRun>> {
    val out = mutableListOf<List<TextRun>>()
    var line = listOf<TextRun>()
    fun end() {
        tidied(line).takeIf { it.isNotEmpty() }?.let { out += it }
        line = emptyList()
    }
    fun add(text: String, href: String?) {
        val last = line.lastOrNull()
        line = if (last != null && last.href == href) line.dropLast(1) + last.copy(text = last.text + text) else line + TextRun(text, href)
    }
    fun walk(node: HtmlNode, href: String?) {
        for (child in node.children) {
            when {
                child.isText -> add(child.text, href)
                child.tag == "br" -> end()
                UNSHOWN.any(child::hasClass) -> Unit
                else -> {
                    if (child.tag in BLOCK_TAGS) end()
                    if (child.tag == "td" || child.tag == "th") add(" ", null)
                    walk(child, if (child.tag == "a") linkOf(child.attributes["href"]) else href)
                    if (child.tag in BLOCK_TAGS) end()
                }
            }
        }
    }
    walk(buildTree(html), null)
    end()
    return out
}

/** Single spaces, none at either end, and no empty pieces. */
private fun tidied(line: List<TextRun>): List<TextRun> {
    val out = mutableListOf<TextRun>()
    for (run in line) {
        val text = buildString {
            var before = out.lastOrNull()?.text?.last() ?: ' '
            for (char in run.text) {
                val next = if (isSpace(char)) ' ' else char
                if (next != ' ' || before != ' ') append(next)
                before = next
            }
        }
        if (text.isNotEmpty()) out += run.copy(text = text)
    }
    val last = out.lastOrNull() ?: return emptyList()
    val end = last.text.trimEnd(' ')
    return if (end.isEmpty()) tidied(out.dropLast(1)) else out.dropLast(1) + last.copy(text = end)
}
