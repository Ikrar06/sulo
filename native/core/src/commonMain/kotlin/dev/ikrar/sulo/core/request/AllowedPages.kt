package dev.ikrar.sulo.core.request

import dev.ikrar.sulo.core.net.Address
import dev.ikrar.sulo.core.net.isPlainNumber

public const val MY_PAGE: String = "/my/"
public const val ATTENDANCE_PAGE: String = "/mod/attendance/view.php"
public const val ASSIGN_PAGE: String = "/mod/assign/view.php"
public const val GRADE_OVERVIEW_PAGE: String = "/grade/report/overview/index.php"
public const val COURSE_REPORT_PAGE: String = "/grade/report/user/index.php"

private val attendanceParameters = setOf("id", "mode", "view")

/** Words of the attendance pages that record something. Refused wherever they stand in the address. */
private val attendanceForbidden =
    listOf("take", "sessions.php", "submit", "sesskey", "status", "remarks", "self", "password")

/**
 * The full address of a page Sulo may read, or null. Each page has its own rule, so nothing that could change data
 * or show another student gets through.
 */
internal fun allowedPageUrl(pathAndQuery: String): String? {
    if (!pathAndQuery.startsWith('/') || pathAndQuery.startsWith("//")) return null
    // Sulo writes these addresses itself, in plain characters.
    if (pathAndQuery.any { it <= ' ' || it > '~' }) return null
    val address = Address.parse(Limits.SIKOLA_ORIGIN + pathAndQuery) ?: return null
    val allowed = when (address.path) {
        MY_PAGE, GRADE_OVERVIEW_PAGE -> true
        ATTENDANCE_PAGE -> isAttendanceView(address, pathAndQuery)
        ASSIGN_PAGE, COURSE_REPORT_PAGE -> hasOnlyAnId(address)
        else -> false
    }
    if (!allowed) return null
    return address.origin + address.path + if (address.query.isEmpty()) "" else "?${address.query}"
}

private fun isAttendanceView(address: Address, written: String): Boolean =
    attendanceForbidden.none { written.contains(it, ignoreCase = true) } &&
        address.parameters.all { it.name in attendanceParameters && isPlainNumber(it.value, Int.MAX_VALUE) } &&
        address.parameter("id") != null

private fun hasOnlyAnId(address: Address): Boolean {
    val only = address.parameters.singleOrNull() ?: return false
    return only.name == "id" && isPlainNumber(only.value, maxDigits = 10) && only.value.toLong() > 0
}
