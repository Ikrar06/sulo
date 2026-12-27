package dev.ikrar.sulo.core.check

import dev.ikrar.sulo.core.net.httpDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CheckPaceTest {
    private val phone = PhoneState(isOpen = false, isOnline = true, isUnmetered = false, isCharging = false, isSavingPower = false, batteryPercent = 80, minuteOfDay = 12 * 60)
    private fun minutes(state: PhoneState) = nextCheckSeconds(state)?.div(60)

    @Test
    fun followsThePhone() {
        assertEquals(15, minutes(phone))
        assertEquals(5, minutes(phone.copy(isUnmetered = true)))
        assertEquals(5, minutes(phone.copy(isCharging = true)))
        assertEquals(2, minutes(phone.copy(isOpen = true)))
        assertEquals(2, minutes(phone.copy(isOpen = true, minuteOfDay = 2 * 60)), "open at night is still open")
        assertEquals(10, minutes(phone.copy(isOpen = true, isSavingPower = true)))
        assertEquals(60, minutes(phone.copy(isUnmetered = true, isSavingPower = true)))
        assertEquals(120, minutes(phone.copy(batteryPercent = 15)))
        assertEquals(5, minutes(phone.copy(batteryPercent = 15, isCharging = true)))
        assertEquals(15, minutes(phone.copy(batteryPercent = null)))
        assertNull(minutes(phone.copy(isOnline = false, isOpen = true)))
    }

    @Test
    fun theNightIsFromElevenToSix() {
        val at = { hour: Int, minute: Int -> minutes(phone.copy(minuteOfDay = hour * 60 + minute)) }
        assertEquals(listOf(60, 15, 15, 60), listOf(at(5, 59), at(6, 0), at(22, 59), at(23, 0)))
    }

    @Test
    fun readsADateHeader() {
        assertEquals(1798375380, httpDate("Sun, 27 Dec 2026 12:43:00 GMT"))
        for (wrong in listOf("", "Sunday, 27-Dec-26 12:43:00 GMT", "Sun, 27 Des 2026 12:43:00 GMT", "Sun, 31 Feb 2026 12:43:00 GMT", "Sun, 27 Dec 2026 12:43:00 +0800")) {
            assertNull(httpDate(wrong), wrong)
        }
    }
}
