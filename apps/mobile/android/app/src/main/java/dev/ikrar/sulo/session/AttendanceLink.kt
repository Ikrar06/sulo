package dev.ikrar.sulo.session

/**
 * The one SIKOLA address the attendance scanner may open (1.2.0): what a
 * lecturer's QR code holds, `/mod/attendance/attendance.php?qrpass=<code>&sessid=<number>`
 * (`qrpass` is absent for a session without a password). Anything else is
 * refused before anything opens, and the address is rebuilt from its checked
 * parts, never passed through as scanned.
 *
 * The same plain text rules as packages/core/src/sikola/attendance-link.ts,
 * run on the same vectors (attendance-link-vectors.json). Pure, no android.*.
 * The code is a secret for the seconds it lives: never stored, never logged.
 */
object AttendanceLink {
    const val PAGE = "${Sikola.ORIGIN}/mod/attendance/attendance.php"
    const val LINK_MAX = 400
    const val PASS_MAX = 100
    private val SESSION = Regex("^[1-9][0-9]{0,9}$")
    private const val KEPT = "-._~!$'()*+,;:@/?%="

    private fun kept(c: Char) = c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c in KEPT

    /** The code with everything outside the kept set written as UTF-8 percent bytes; null for a control character. */
    private fun encodePass(pass: String): String? {
        val out = StringBuilder()
        var i = 0
        while (i < pass.length) {
            val cp = pass.codePointAt(i)
            val n = Character.charCount(cp)
            if (cp < 0x20 || cp == 0x7f) return null
            // A lone surrogate is not text.
            if (n == 1 && Character.isSurrogate(pass[i])) return null
            if (n == 1 && kept(pass[i])) out.append(pass[i])
            else for (b in String(Character.toChars(cp)).toByteArray(Charsets.UTF_8)) out.append('%').append("%02X".format(b.toInt() and 0xff))
            i += n
        }
        return out.toString()
    }

    /** The address to open for what a QR code held, or null. */
    fun urlFor(scanned: String): String? {
        val text = scanned.trim { it == ' ' || it == '\n' || it == '\r' || it == '\t' || it == '\u000B' || it == '\u000C' || it == ' ' || it == '﻿' || Character.isWhitespace(it) }
        if (text.codePointCount(0, text.length) > LINK_MAX || !text.startsWith("$PAGE?")) return null
        val query = text.substring(PAGE.length + 1)
        if (query.contains('#')) return null
        var sessid: String? = null
        var qrpass: String? = null
        for (pair in query.split('&')) {
            val eq = pair.indexOf('=')
            if (eq < 0) return null
            val key = pair.substring(0, eq)
            val value = pair.substring(eq + 1)
            if (key == "sessid" && sessid == null && SESSION.matches(value)) sessid = value
            else if (key == "qrpass" && qrpass == null && value.codePointCount(0, value.length) <= PASS_MAX) qrpass = value
            else return null
        }
        val id = sessid ?: return null
        val pass = qrpass?.takeIf { it.isNotEmpty() } ?: return "$PAGE?sessid=$id"
        val encoded = encodePass(pass) ?: return null
        return "$PAGE?qrpass=$encoded&sessid=$id"
    }
}
