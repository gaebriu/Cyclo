package com.gaebriu.cyclo.reminder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClockAppTest {
    @Test
    fun justOnceSendsNoDays() = assertNull(ClockApp.alarmDays(0))

    @Test
    fun maskBitsBecomeCalendarDays() {
        // bit 0 = domingo (Calendar.SUNDAY = 1), bit 6 = sábado (7).
        assertEquals(listOf(1, 7), ClockApp.alarmDays(0b1000001))
        assertEquals(listOf(2, 3, 4, 5, 6), ClockApp.alarmDays(0b0111110))
    }
}
