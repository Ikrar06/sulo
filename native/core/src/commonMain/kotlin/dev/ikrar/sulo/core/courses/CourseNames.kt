package dev.ikrar.sulo.core.courses

import dev.ikrar.sulo.core.model.CourseRecord
import dev.ikrar.sulo.core.model.ParsedCourseName
import dev.ikrar.sulo.core.text.isSpace
import dev.ikrar.sulo.core.text.trimSpace

private const val CODE_LENGTH = 11
private const val LINE_ENDS = "\n\r\u2028\u2029"

/**
 * SIKOLA writes NAME [class letter] [(program)] [CODE] in capitals, e.g. "MEKANIKA TANAH II C (TEKNIK SIPIL)
 * [23D01234567]". I, V and X are never class letters, because they end Roman numerals.
 */
public fun parseCourseName(fullname: String): ParsedCourseName {
    val trimmed = fullname.trimSpace()
    val open = trimmed.length - CODE_LENGTH - 2
    val hasCode = open > 0 && trimmed[open] == '[' && trimmed.endsWith(']') &&
        trimmed.substring(open + 1, trimmed.length - 1).all { it in '0'..'9' || it in 'A'..'Z' }
    if (!hasCode) return unmatched(trimmed)

    val beforeCode = trimmed.substring(0, open).trimEnd(::isSpace)
    val program = programAtEnd(beforeCode)
    val withClass = if (program == null) beforeCode else beforeCode.substring(0, beforeCode.length - program.length - 2).trimEnd(::isSpace)
    val classLetter = withClass.lastOrNull()?.takeIf { withClass.length > 2 && isClassLetter(it) && isSpace(withClass[withClass.length - 2]) }
    val name = if (classLetter == null) withClass else withClass.dropLast(1).trimEnd(::isSpace)
    if (name.isEmpty() || name.any { it in LINE_ENDS }) return unmatched(trimmed)
    return ParsedCourseName(name, classLetter?.toString(), program?.trimSpace(), trimmed.substring(open + 1, trimmed.length - 1), matched = true)
}

private fun unmatched(name: String) = ParsedCourseName(name, classLetter = null, program = null, code = null, matched = false)

private fun isClassLetter(char: Char): Boolean = char in 'A'..'Z' && char !in "IVX"

/** What stands between parentheses at the end, when a name and a space come before it. */
private fun programAtEnd(text: String): String? {
    if (!text.endsWith(')')) return null
    val open = text.lastIndexOf('(')
    if (open < 2 || !isSpace(text[open - 1])) return null
    return text.substring(open + 1, text.length - 1).takeIf { it.isNotEmpty() && ')' !in it }
}

// Kept short: words are added only when they appear in real names.
private val KEEP_UPPERCASE = setOf("BMI", "IPTEKS", "TIK", "K3", "SIG", "CAD", "MKU", "PKN", "KKN")
private val ROMAN_NUMERALS = setOf("I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X")
private val LOWERCASE_WORDS =
    setOf("dan", "di", "ke", "dari", "untuk", "atau", "pada", "dengan", "yang", "dalam", "terhadap", "bagi", "serta")

/** "ANALISA STRUKTUR I" as "Analisa Struktur I". A name that already has small letters stays as it is. */
public fun toDisplayCase(name: String): String {
    if (name.any { it in 'a'..'z' }) return name
    val words = name.map { if (isSpace(it)) ' ' else it }.joinToString("").split(' ').filter { it.isNotEmpty() }
    return words.mapIndexed { index, word -> titleWord(word, isFirst = index == 0) }.joinToString(" ")
}

private fun titleWord(word: String, isFirst: Boolean): String {
    if (word in ROMAN_NUMERALS || word in KEEP_UPPERCASE || word.any { it in '0'..'9' }) return word
    val lower = word.lowercase()
    if (!isFirst && lower in LOWERCASE_WORDS) return lower
    return lower.split('-').joinToString("-") { part -> if (part.isEmpty()) part else part[0].uppercase() + part.substring(1) }
}

/** The name shown everywhere: the user's own, or SIKOLA's made readable. */
public fun courseAlias(course: CourseRecord): String = course.alias ?: toDisplayCase(course.parsed.name)

/** With the class letter, for lists: "Analisa Struktur I B". */
public fun courseNameWithClass(course: CourseRecord): String = withClass(courseAlias(course), course)

/** SIKOLA's name whatever the user chose, readable and with its class letter. */
public fun sikolaName(course: CourseRecord): String =
    if (course.parsed.matched) withClass(toDisplayCase(course.parsed.name), course) else toDisplayCase(course.fullname)

private fun withClass(name: String, course: CourseRecord): String =
    course.parsed.classLetter.let { if (it.isNullOrEmpty()) name else "$name $it" }
