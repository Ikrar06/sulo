package dev.ikrar.sulo.core.account

import dev.ikrar.sulo.core.html.cellText

private const val LONGEST = 80

/** The student's own name as SIKOLA gives it, in letters one can read: the campus writes it in capitals. Empty when there is none. */
internal fun studentName(raw: String): String {
    val name = cellText(raw).take(LONGEST).trim()
    if (name.any { it.isLowerCase() }) return name
    // After a hyphen or an apostrophe a new part begins too, and a title such as "A.ST." keeps its capitals.
    return name.lowercase().mapIndexed { at, letter ->
        if (at == 0 || name[at - 1] in " -'.") letter.uppercaseChar() else letter
    }.joinToString("")
}
