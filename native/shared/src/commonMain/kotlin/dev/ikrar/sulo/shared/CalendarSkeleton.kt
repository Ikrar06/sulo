package dev.ikrar.sulo.shared

/** Bar widths of one row while loading. [pill]: the end is "Sekarang", otherwise a round button, or nothing. */
public data class CalendarBones(val name: Int, val line: Int, val pill: Boolean = false, val button: Boolean = false)

/** Read from the Figma frame "Memuat Kalender": three days, their heading's bar and the date's. */
public object CalendarSkeleton {
    public val days: List<CalendarDayBones> = listOf(
        CalendarDayBones(56, 89, listOf(CalendarBones(121, 68, pill = true), CalendarBones(128, 196, button = true), CalendarBones(142, 166, button = true))),
        CalendarDayBones(51, 88, listOf(CalendarBones(163, 68), CalendarBones(94, 202, button = true))),
        CalendarDayBones(43, 88, listOf(CalendarBones(71, 60), CalendarBones(153, 202, button = true))),
    )
}

public data class CalendarDayBones(val title: Int, val date: Int, val rows: List<CalendarBones>)
