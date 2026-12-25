package dev.ikrar.sulo.shared

/**
 * A name too long for its place keeps its beginning and its end, "Laporan prak…kelompok 3.pdf", because what tells two
 * names apart is often at the end. [fits] says whether a text has room; the longest one that does is given back.
 */
public fun cutMiddle(text: String, fits: (String) -> Boolean): String {
    if (fits(text)) return text
    var best = DOTS
    var low = 1
    var high = text.length - 1
    while (low <= high) {
        val count = (low + high) / 2
        val next = keeping(text, count)
        if (fits(next)) {
            best = next
            low = count + 1
        } else {
            high = count - 1
        }
    }
    return best
}

/** A heading shows the whole name, but one this long would fill the screen in the largest letters. */
public fun isLongTitle(name: String): Boolean = name.length > 40

private const val DOTS = "…"

/** [count] letters in all, a little more of them from the beginning. Never half of an emoji. */
private fun keeping(text: String, count: Int): String {
    val end = count * 2 / 5
    val first = text.take(count - end).dropLastWhile { it.isHighSurrogate() || it.isWhitespace() }
    val last = text.takeLast(end).dropWhile { it.isLowSurrogate() || it.isWhitespace() }
    return first + DOTS + last
}
