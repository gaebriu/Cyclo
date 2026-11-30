package com.gaebriu.cyclo.data

import com.gaebriu.cyclo.ui.routine.RepeatOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** save-routine-b (Cyclo 3.2.6): só há mudanças por guardar quando a rotina é mesmo outra. */
class RoutineDraftTest {
    private val saved = RoutineDraft("Gym", 6, 30, RepeatOption.Everyday, 0b0000010)

    @Test
    fun wakeTimeChangedThenRestored() {
        assertFalse(saved.copy(wakeHour = 7).sameAs(saved))
        assertTrue(saved.copy(wakeHour = 7).copy(wakeHour = 6).sameAs(saved))
    }

    @Test
    fun daysOnlyCountWithSelectedDays() {
        assertTrue(saved.copy(daysMask = 0b1111111).sameAs(saved))
        val days = saved.copy(repeat = RepeatOption.SelectedDays)
        assertFalse(days.copy(daysMask = 0b0000100).sameAs(days))
        assertFalse(days.sameAs(saved))
    }

    @Test
    fun nameComparedTrimmed() {
        assertTrue(saved.copy(name = " Gym ").sameAs(saved))
        assertFalse(saved.copy(name = "Run").sameAs(saved))
    }

    @Test
    fun blankBoxKeepsSavedName() {
        assertEquals("Gym", routineNameToSave("  ", "Gym", "Routine 2", 39))
        assertEquals("Routine 2", routineNameToSave("", "", "Routine 2", 39))
        assertEquals("Run", routineNameToSave(" Run ", "Gym", "Routine 2", 39))
        assertEquals(3, routineNameToSave("abcdef", "", "x", 3).length)
    }
}
