package dev.ikrar.sulo.core.html

import dev.ikrar.sulo.core.text.collapseSpace
import dev.ikrar.sulo.core.text.isSpace

/** An element, or a piece of text when [tag] is empty. */
internal class HtmlNode(
    val tag: String,
    val attributes: Map<String, String?> = emptyMap(),
    val parent: HtmlNode? = null,
    val text: String = "",
) {
    private val content = mutableListOf<HtmlNode>()
    val children: List<HtmlNode> get() = content
    val isText: Boolean get() = tag.isEmpty()

    internal fun add(child: HtmlNode) { content += child }
}

private class ImpliedClose(val close: Set<String>, val boundary: Set<String>)

private val CELLS = setOf("td", "th")
private val GROUPS = setOf("tbody", "thead", "tfoot")
private val CELL = ImpliedClose(CELLS, setOf("tr", "table"))
private val GROUP = ImpliedClose(GROUPS + CELLS + "tr", setOf("table"))

/** Opening one of these closes an open one of its kind, as browsers do, but never past the boundary. */
private val IMPLIED_CLOSE = mapOf(
    "td" to CELL,
    "th" to CELL,
    "tr" to ImpliedClose(CELLS + "tr", GROUPS + "table"),
    "tbody" to GROUP,
    "thead" to GROUP,
    "tfoot" to GROUP,
    "li" to ImpliedClose(setOf("li"), setOf("ul", "ol")),
    "option" to ImpliedClose(setOf("option"), setOf("select", "datalist")),
    "p" to ImpliedClose(setOf("p"), setOf("div", "li", "td", "th", "section", "body")),
)
private val VOID_TAGS = setOf(
    "area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "param", "source", "track", "wbr",
)
private const val ROOT = "#root"

/** The elements and text of a page, without scripts, styles, titles and comments. */
internal fun buildTree(html: String): HtmlNode {
    val root = HtmlNode(ROOT)
    var open = root
    for (token in tokenizeHtml(html)) {
        when (token.kind) {
            TokenKind.TEXT -> open.add(HtmlNode("", parent = open, text = decodeEntities(token.text)))
            TokenKind.OPEN -> {
                val tag = token.text.lowercase()
                IMPLIED_CLOSE[tag]?.let { rule -> open = closest(open, rule.close, rule.boundary)?.parent ?: open }
                val attributes = token.attributes.associate { it.name.lowercase() to it.value?.let(::decodeEntities) }
                val element = HtmlNode(tag, attributes, open)
                open.add(element)
                if (!token.closesItself && tag !in VOID_TAGS) open = element
            }
            TokenKind.CLOSE -> open = closest(open, setOf(token.text.lowercase()), emptySet())?.parent ?: open
            TokenKind.RAW, TokenKind.COMMENT -> Unit
        }
    }
    return root
}

private fun closest(from: HtmlNode, tags: Set<String>, stopAt: Set<String>): HtmlNode? {
    var node: HtmlNode? = from
    while (node != null && node.tag != ROOT) {
        if (node.tag in stopAt) return null
        if (node.tag in tags) return node
        node = node.parent
    }
    return null
}

private val ENTITY = Regex("&(#[0-9]{1,7}|#x[0-9a-fA-F]{1,6}|[A-Za-z]{2,8});")
private val NAMED = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ")

internal fun decodeEntities(text: String): String {
    if ('&' !in text) return text
    return ENTITY.replace(text) { match ->
        val name = match.groupValues[1]
        when {
            name.startsWith("#x") -> character(name.substring(2).toInt(16)) ?: match.value
            name.startsWith("#") -> character(name.substring(1).toInt()) ?: match.value
            else -> NAMED[name.lowercase()] ?: match.value
        }
    }
}

private fun character(code: Int): String? = when (code) {
    in 1..0xffff -> code.toChar().toString()
    in 0x10000..0x10ffff -> {
        val rest = code - 0x10000
        charArrayOf((0xd800 + (rest shr 10)).toChar(), (0xdc00 + (rest and 0x3ff)).toChar()).concatToString()
    }
    else -> null
}

/** Every element under this one, in the order of the page. */
internal fun HtmlNode.elements(tag: String? = null): List<HtmlNode> = buildList {
    fun walk(node: HtmlNode) {
        for (child in node.children) {
            if (child.isText) continue
            if (tag == null || child.tag == tag) add(child)
            walk(child)
        }
    }
    walk(this@elements)
}

internal fun HtmlNode.childElements(tag: String? = null): List<HtmlNode> =
    children.filter { !it.isText && (tag == null || it.tag == tag) }

/** All text under this node, with single spaces. */
internal fun HtmlNode.allText(): String {
    if (isText) return text.collapseSpace()
    val parts = mutableListOf<String>()
    fun walk(node: HtmlNode) {
        for (child in node.children) if (child.isText) parts += child.text else walk(child)
    }
    walk(this)
    return parts.joinToString(" ").collapseSpace()
}

/** The text before the first line break, without the elements in [skip]. */
internal fun HtmlNode.firstLine(skip: Set<String> = setOf("small")): String {
    val parts = mutableListOf<String>()
    for (child in children) {
        when {
            child.isText -> parts += child.text
            child.tag == "br" -> if (parts.any { part -> part.any { !isSpace(it) } }) break
            child.tag !in skip -> parts += child.allText()
        }
    }
    return parts.joinToString(" ").collapseSpace()
}

/** Only the text directly in this element. */
internal fun HtmlNode.ownText(): String = children.filter { it.isText }.joinToString(" ") { it.text }.collapseSpace()

internal fun HtmlNode.hasClass(name: String): Boolean =
    attributes["class"].orEmpty().collapseSpace().split(' ').contains(name)
