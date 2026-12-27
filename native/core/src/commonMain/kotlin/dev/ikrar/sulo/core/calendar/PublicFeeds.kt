package dev.ikrar.sulo.core.calendar

/** Calendars any calendar app can subscribe to. Sulo itself never reads them. */
public enum class PublicFeed(public val url: String) {
    CORE_S1("${BASE}sulo-inti-s1.ics"),
    GRADUATION("${BASE}sulo-wisuda.ics"),
    HOLIDAYS("${BASE}sulo-libur-nasional.ics"),
}

private const val BASE = "https://ikrar06.github.io/sulo-data/calendar/"
