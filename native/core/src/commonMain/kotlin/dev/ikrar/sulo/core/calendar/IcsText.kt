package dev.ikrar.sulo.core.calendar

/** Text inside a calendar file (RFC 5545). */
internal fun escapeIcsText(value: String): String =
    value.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\r\n", "\\n").replace("\n", "\\n")

private const val FIRST_LINE_BYTES = 75

/** Continuation lines start with a space, which counts. */
private const val NEXT_LINE_BYTES = 74

/** Folds a line at 75 UTF-8 bytes, never inside a character. */
internal fun foldIcsLine(line: String): String {
    val out = StringBuilder()
    var limit = FIRST_LINE_BYTES
    var size = 0
    var i = 0
    while (i < line.length) {
        val pair = line[i].isHighSurrogate() && i + 1 < line.length && line[i + 1].isLowSurrogate()
        val bytes = if (pair) 4 else utf8Bytes(line[i])
        if (size + bytes > limit) {
            out.append("\r\n ")
            limit = NEXT_LINE_BYTES
            size = 0
        }
        out.append(line, i, i + if (pair) 2 else 1)
        size += bytes
        i += if (pair) 2 else 1
    }
    return out.toString()
}

private fun utf8Bytes(char: Char): Int = when {
    char.code < 0x80 -> 1
    char.code < 0x800 -> 2
    else -> 3
}
