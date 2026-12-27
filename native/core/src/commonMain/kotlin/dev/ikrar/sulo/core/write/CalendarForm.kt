package dev.ikrar.sulo.core.write

import dev.ikrar.sulo.core.net.formBody
import dev.ikrar.sulo.core.platform.FormField
import dev.ikrar.sulo.core.time.localParts

/** SIKOLA reads the parts of a form's time in its own zone, whatever zone the phone is in. */
internal const val SIKOLA_TIME_ZONE: String = "Asia/Makassar"
private const val NAME_MAX = 255

/** The form Moodle's own "New event" dialog posts, for one user event with a name and a start time. */
internal fun userEventForm(userId: Long, name: String, at: Long): String {
    val time = localParts(at, SIKOLA_TIME_ZONE)
    val (year, month, day) = time.dateKey.split('-').map(String::toInt)
    val fields = listOf(
        "id" to "0",
        "userid" to "$userId",
        "modulename" to "",
        "instance" to "0",
        "visible" to "1",
        "sesskey" to SESSKEY_FORM_MARKER,
        "_qf__core_calendar_local_event_forms_create" to "1",
        "name" to name.take(NAME_MAX),
        "timestart[day]" to "$day",
        "timestart[month]" to "$month",
        "timestart[year]" to "$year",
        "timestart[hour]" to "${time.minuteOfDay / 60}",
        "timestart[minute]" to "${time.minuteOfDay % 60}",
        "eventtype" to "user",
        "duration" to "0",
    )
    return formBody(fields.map { FormField(it.first, it.second) })
}
