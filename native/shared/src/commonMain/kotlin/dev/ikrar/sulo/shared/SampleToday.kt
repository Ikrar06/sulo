package dev.ikrar.sulo.shared

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant

/** Made-up numbers, as drawn. */
internal fun sampleStudy(now: Long, zone: TimeZone, start: SampleStart): StudyFacts {
    if (start == SampleStart.UNCONNECTED || start == SampleStart.NOTHING) return StudyFacts()
    val today = localDate(now, zone)
    return StudyFacts(
        neosiaAt = now - 2 * 86_400,
        sipakamaseAt = now,
        gpa = "3,54",
        creditsDone = 86,
        creditsAll = 144,
        mkpkDone = 8,
        surveyMissing = true,
        loose = 2,
        krs = if (start == SampleStart.KRS) {
            KrsFacts(today, today.plus(39, DateTimeUnit.DAY), paid = true, survey = false, credits = 24, chosen = false, adviser = "Dr. Contoh Empat", semester = "Semester Akhir 2026/2027")
        } else {
            null
        },
    )
}

/** The trial's clock: the real one, or one that starts at a chosen moment, so every hour and sky can be looked at. */
public object SampleClock {
    /** [start] as "2026-11-16T13:48". Null or unreadable: the phone's own time. */
    public fun of(start: String?, real: SuloClock): SuloClock {
        val wanted = start?.let { text -> runCatching { LocalDateTime.parse(text) }.getOrNull() } ?: return real
        val shift = wanted.toInstant(TimeZone.currentSystemDefault()).epochSeconds - real.now()
        return SuloClock { real.now() + shift }
    }
}
