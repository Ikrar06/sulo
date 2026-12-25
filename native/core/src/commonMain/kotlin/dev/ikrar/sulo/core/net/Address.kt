package dev.ikrar.sulo.core.net

import dev.ikrar.sulo.core.platform.FormField

/**
 * A web address, read strictly. Browsers repair odd addresses (a backslash, a tab, "..", a user name before the
 * host); this refuses them, because SIKOLA never writes them and a repaired address is not the one that was checked.
 */
public class Address private constructor(
    public val origin: String,
    /** Percent escapes stay as written. */
    public val path: String,
    /** Without the question mark; empty when there is none. */
    public val query: String,
    /** Without the hash sign; empty when there is none. */
    public val fragment: String,
) {
    /** Every query parameter in order, decoded the way a form is ("+" is a space). */
    public val parameters: List<FormField> by lazy { parseForm(query) }

    /** The first value of a parameter, or null when it is absent. */
    public fun parameter(name: String): String? = parameters.valueOf(name)

    public companion object {
        public fun parse(text: String): Address? {
            val trimmed = text.trim { it <= ' ' }
            if (trimmed.any { it < ' ' || it == '\u007f' || it == '\\' }) return null
            val scheme = trimmed.substringBefore("://", "").asciiLowercase()
            if (scheme != "https" && scheme != "http") return null
            val rest = trimmed.substring(scheme.length + 3)
            val authority = rest.takeWhile { it != '/' && it != '?' && it != '#' }
            val origin = originOf(scheme, authority) ?: return null
            val tail = rest.substring(authority.length)
            val beforeFragment = tail.substringBefore('#')
            val path = beforeFragment.substringBefore('?').ifEmpty { "/" }
            if (path.split('/').any(::isDotSegment)) return null
            return Address(origin, path, beforeFragment.substringAfter('?', ""), tail.substringAfter('#', ""))
        }

        private fun originOf(scheme: String, authority: String): String? {
            val host = authority.substringBefore(':').asciiLowercase()
            val port = authority.substringAfter(':', "")
            if (host.isEmpty() || !host.all { it in 'a'..'z' || it in '0'..'9' || it == '.' || it == '-' }) return null
            if (port.length > 5 || !port.all { it in '0'..'9' }) return null
            val standard = if (scheme == "https") "443" else "80"
            return if (port.isEmpty() || port == standard) "$scheme://$host" else "$scheme://$host:$port"
        }

        private fun isDotSegment(segment: String): Boolean {
            val plain = segment.replace("%2e", ".", ignoreCase = true)
            return plain == "." || plain == ".."
        }
    }
}

/** The fields of a query or a form body, in order. */
internal fun parseForm(text: String): List<FormField> = text.split('&').filter { it.isNotEmpty() }.map {
    FormField(decodeForm(it.substringBefore('=')), decodeForm(it.substringAfter('=', "")))
}

/** The body of a form, as URLSearchParams writes it. */
internal fun formBody(fields: List<FormField>): String =
    fields.joinToString("&") { "${encodeFormPart(it.name)}=${encodeFormPart(it.value)}" }

private fun encodeFormPart(text: String): String = encodeBytes(text, "*-._ ").replace(' ', '+')

/** The first value of a field, or null when it is absent. */
internal fun List<FormField>.valueOf(name: String): String? = firstOrNull { it.name == name }?.value

/** 1 to [maxDigits] ASCII digits and nothing else. `isDigit` would also accept digits of other scripts. */
internal fun isPlainNumber(text: String, maxDigits: Int): Boolean =
    text.length in 1..maxDigits && text.all { it in '0'..'9' }

internal fun String.asciiLowercase(): String =
    if (none { it in 'A'..'Z' }) this else map { if (it in 'A'..'Z') it + 32 else it }.joinToString("")

private fun hexDigit(char: Char): Int = when (char) {
    in '0'..'9' -> char - '0'
    in 'a'..'f' -> char - 'a' + 10
    in 'A'..'F' -> char - 'A' + 10
    else -> -1
}

/** A broken percent escape stays as written, as in URLSearchParams. */
internal fun decodeForm(text: String): String {
    if (text.none { it == '%' || it == '+' }) return text
    val source = text.encodeToByteArray()
    val out = ByteArray(source.size)
    var size = 0
    var i = 0
    while (i < source.size) {
        val char = source[i].toInt().toChar()
        val high = if (char == '%' && i + 2 < source.size) hexDigit(source[i + 1].toInt().toChar()) else -1
        val low = if (high >= 0) hexDigit(source[i + 2].toInt().toChar()) else -1
        if (low >= 0) {
            out[size++] = (high * 16 + low).toByte()
            i += 3
        } else {
            out[size++] = if (char == '+') ' '.code.toByte() else source[i]
            i += 1
        }
    }
    return out.decodeToString(0, size)
}

/** encodeURIComponent: everything but letters, digits and -_.!~*'() as UTF-8 percent bytes. */
internal fun encodeComponent(text: String): String = encodeBytes(text, "-_.!~*'()")

internal fun encodeBytes(text: String, kept: String): String = buildString {
    for (byte in text.encodeToByteArray()) {
        val char = (byte.toInt() and 0xff).toChar()
        if (char in 'a'..'z' || char in 'A'..'Z' || char in '0'..'9' || char in kept) {
            append(char)
        } else {
            append('%').append("0123456789ABCDEF"[char.code shr 4]).append("0123456789ABCDEF"[char.code and 15])
        }
    }
}
