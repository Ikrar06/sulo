package dev.ikrar.sulo.shared

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SkyMoodTest {
    private val zone = TimeZone.of("Asia/Makassar")
    private fun sky(clock: String, dark: Boolean = false) =
        SkyMood.at(LocalDateTime.parse("2026-11-16T$clock").toInstant(zone).epochSeconds, dark, zone)

    @Test
    fun theSkyFollowsTheHour() {
        val light = listOf("03:59", "04:00", "10:59", "11:00", "14:59", "15:00", "17:59", "18:00").map { sky(it) }
        assertEquals(
            listOf(SkyMood.NIGHT, SkyMood.MORNING, SkyMood.MORNING, SkyMood.NOON, SkyMood.NOON, SkyMood.AFTERNOON, SkyMood.AFTERNOON, SkyMood.NIGHT),
            light,
        )
    }

    @Test
    fun darkModeIsNotNight() {
        assertEquals(SkyMood.NOON_DARK, sky("12:00", dark = true))
        assertEquals(sky("20:00"), sky("20:00", dark = true))
        assertTrue(sky("20:00").dark && sky("08:00", dark = true).dark && !sky("16:00").dark)
    }
}
