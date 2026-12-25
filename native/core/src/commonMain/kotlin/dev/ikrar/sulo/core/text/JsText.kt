package dev.ikrar.sulo.core.text

// Text handled the way JavaScript does it. Kotlin's own trim() and \s know another set of spaces, and differ again
// between Android and the iPhone.

/** What \s matches and trim() removes in JavaScript. */
internal fun isSpace(char: Char): Boolean = when (char) {
    ' ', '\t', '\n', '\u000b', '\u000c', '\r', '\u00a0', '\u1680', '\u2028', '\u2029', '\u202f', '\u205f', '\u3000', '\ufeff' -> true
    else -> char in '\u2000'..'\u200a'
}

internal fun String.trimSpace(): String = trim(::isSpace)

/** Trimmed, with every run of spaces as one. */
internal fun String.collapseSpace(): String = buildString {
    var pending = false
    for (char in this@collapseSpace) {
        if (isSpace(char)) {
            pending = isNotEmpty()
        } else {
            if (pending) append(' ')
            pending = false
            append(char)
        }
    }
}

internal fun isAsciiLetter(char: Char): Boolean = char in 'a'..'z' || char in 'A'..'Z'

/** What \w matches in JavaScript. */
internal fun isWordChar(char: Char): Boolean = isAsciiLetter(char) || char in '0'..'9' || char == '_'
