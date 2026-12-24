package dev.ikrar.sulo.shared

import kotlinx.datetime.TimeZone

/**
 * The sky shows the real hour, by the phone's own clock. Dark mode is not night: its morning, noon and afternoon are the
 * same skies dimmed, and only the night has stars. Every screen asks here, so no two can ever disagree.
 */
public enum class SkyMood {
    MORNING, NOON, AFTERNOON, NIGHT, MORNING_DARK, NOON_DARK, AFTERNOON_DARK;

    /** Light words belong on it. True for the night in light mode too, which looks the same in both. */
    public val dark: Boolean get() = this >= NIGHT

    public companion object {
        public fun at(now: Long, dark: Boolean): SkyMood = at(now, dark, TimeZone.currentSystemDefault())

        /** The hours of 1.2.0's greeting (`mobile-greeting.ts`), so words and sky change together. */
        internal fun at(now: Long, dark: Boolean, zone: TimeZone): SkyMood = when (Deadlines.minuteOf(now, zone) / 60) {
            in 4..10 -> if (dark) MORNING_DARK else MORNING
            in 11..14 -> if (dark) NOON_DARK else NOON
            in 15..17 -> if (dark) AFTERNOON_DARK else AFTERNOON
            else -> NIGHT
        }
    }
}
