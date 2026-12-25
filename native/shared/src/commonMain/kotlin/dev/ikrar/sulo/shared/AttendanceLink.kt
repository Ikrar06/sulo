package dev.ikrar.sulo.shared

/**
 * The one SIKOLA address a scanned code may lead to: `/mod/attendance/attendance.php?qrpass=<code>&sessid=<number>`,
 * with `qrpass` left out for a meeting without a password. Everything else is refused, and the address is rebuilt from its
 * checked parts, never passed on as scanned. The same rules and cases as packages/core/src/sikola/attendance-link.ts.
 *
 * The code is a secret for the seconds it lives: never stored, never logged, never part of a state.
 */
internal object AttendanceLink {
    private const val PAGE = "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php"
    private const val LINK_MAX = 400
    private const val PASS_MAX = 100
    private const val KEPT = "-._~!$'()*+,;:@/?%="
    private val SESSION = Regex("^[1-9][0-9]{0,9}$")

    /** The address to open for what a QR code held, or null. */
    fun urlFor(scanned: String): String? {
        val text = scanned.trim { it.isWhitespace() || it == '\uFEFF' }
        if (letters(text) > LINK_MAX || !text.startsWith("$PAGE?")) return null
        val query = text.substring(PAGE.length + 1)
        if ('#' in query) return null
        var session: String? = null
        var pass: String? = null
        for (pair in query.split('&')) {
            val eq = pair.indexOf('=')
            if (eq < 0) return null
            val key = pair.substring(0, eq)
            val value = pair.substring(eq + 1)
            when {
                key == "sessid" && session == null && SESSION.matches(value) -> session = value
                key == "qrpass" && pass == null && letters(value) <= PASS_MAX -> pass = value
                else -> return null
            }
        }
        if (session == null) return null
        if (pass.isNullOrEmpty()) return "$PAGE?sessid=$session"
        return encoded(pass)?.let { "$PAGE?qrpass=$it&sessid=$session" }
    }

    /** Whole letters: one outside the first plane is written as two. */
    private fun letters(text: String) = text.length - text.count { it.isLowSurrogate() }

    /** What is not kept becomes UTF-8 percent bytes. Null for a control character, or half a letter. */
    private fun encoded(pass: String): String? {
        val out = StringBuilder()
        var i = 0
        while (i < pass.length) {
            val c = pass[i]
            val pair = c.isHighSurrogate() && pass.getOrNull(i + 1)?.isLowSurrogate() == true
            if (c.code < 0x20 || c.code == 0x7F || (c.isSurrogate() && !pair)) return null
            val letter = pass.substring(i, if (pair) i + 2 else i + 1)
            if (c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c in KEPT) {
                out.append(c)
            } else {
                letter.encodeToByteArray().forEach { out.append('%').append((it.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0')) }
            }
            i += letter.length
        }
        return out.toString()
    }
}
