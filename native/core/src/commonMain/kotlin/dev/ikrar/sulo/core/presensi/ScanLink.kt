package dev.ikrar.sulo.core.presensi

import dev.ikrar.sulo.core.net.encodeBytes
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.text.trimSpace

private const val PAGE = "${Limits.SIKOLA_ORIGIN}/mod/attendance/attendance.php"

/** A scanned text longer than this is not an attendance code. */
private const val LINK_MAX = 400

/** A lecturer types a fixed code; the changing ones have 15 characters. */
private const val PASS_MAX = 100
private const val SESSION_DIGITS = 10

/** Left as they are in a code, with letters and digits; the rest is written as UTF-8 percent bytes. */
private const val KEPT = "-._~!$'()*+,;:@/?%="

/**
 * The one address the attendance scanner may open, for a code the user has just scanned. The code in it is a secret
 * for the seconds it lives: use [url] at once, never store, log or pass it on. That is why printing this shows
 * nothing.
 */
public class ScanLink internal constructor(public val url: String) {
    override fun toString(): String = "ScanLink"
}

/** Null for anything but SIKOLA's own attendance address. What is opened is built anew from the checked parts. */
public fun scanLink(scanned: String): ScanLink? {
    val text = scanned.trimSpace()
    if (text.length > LINK_MAX || !text.startsWith("$PAGE?")) return null
    val query = text.substring(PAGE.length + 1)
    if ('#' in query) return null
    var session: String? = null
    var pass: String? = null
    for (pair in query.split('&')) {
        val value = pair.substringAfter('=', "")
        when {
            pair.startsWith("sessid=") && session == null && isSession(value) -> session = value
            pair.startsWith("qrpass=") && pass == null && characters(value) <= PASS_MAX -> pass = value
            else -> return null
        }
    }
    if (session == null || pass != null && !isWritable(pass)) return null
    // A session without a password has no code, or an empty one.
    val code = if (pass.isNullOrEmpty()) "" else "qrpass=${encodeBytes(pass, KEPT)}&"
    return ScanLink("$PAGE?${code}sessid=$session")
}

private fun isSession(text: String) = text.length in 1..SESSION_DIGITS && text[0] != '0' && text.all { it in '0'..'9' }

/** Characters as people count them: one that takes two units is one. */
private fun characters(text: String): Int = text.length - text.indices.count { isPairAt(text, it) }

private fun isPairAt(text: String, index: Int) = text[index].isHighSurrogate() && text.getOrNull(index + 1)?.isLowSurrogate() == true

/** No control characters, and no half of a two-unit character. */
private fun isWritable(text: String): Boolean = text.indices.all { index ->
    val char = text[index]
    when {
        char < ' ' || char == '\u007f' -> false
        char.isHighSurrogate() -> isPairAt(text, index)
        char.isLowSurrogate() -> index > 0 && isPairAt(text, index - 1)
        else -> true
    }
}
