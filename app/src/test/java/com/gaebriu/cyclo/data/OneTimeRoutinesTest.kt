package com.gaebriu.cyclo.data

import com.gaebriu.cyclo.ui.routine.RepeatOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class OneTimeRoutinesTest {
    private val lisbon = ZoneId.of("Europe/Lisbon")
    private val monday = LocalDate.of(2026, 12, 21)
    private val tuesday = monday.plusDays(1)
    private val wednesday = monday.plusDays(2)

    private fun millis(at: LocalDateTime, zone: ZoneId = lisbon) = at.atZone(zone).toInstant().toEpochMilli()

    /** Criada na segunda às 22:00 para as 07:00: acorda na terça. */
    private val once = Routine(1, "Once", 7, 0, RepeatOption.JustOnce, 0, active = true, anchorMillis = millis(monday.atTime(22, 0)))
    private val daily = once.copy(id = 2, repeat = RepeatOption.Everyday)

    private fun sweep(routines: List<Routine>, checked: LocalDate?, today: LocalDate, zone: ZoneId = lisbon) =
        oneTimeSweep(routines, checked, today, zone)

    @Test
    fun staysUntilTheDayItWokeEnds() {
        // Terça: na passagem para o dia em que acorda fica, e durante esse dia não há mais nada a ver.
        assertEquals(listOf(once, daily), sweep(listOf(once, daily), monday, tuesday))
        assertNull(sweep(listOf(once, daily), tuesday, tuesday))
        // Quarta: sai. As que se repetem ficam.
        assertEquals(listOf(daily), sweep(listOf(once, daily), tuesday, wednesday))
    }

    @Test
    fun turningItOnRemovesNothingUntilTheNextDay() {
        val old = once.copy(anchorMillis = millis(monday.minusDays(20).atTime(22, 0)))
        assertNull(sweep(listOf(old), monday, monday))
        assertEquals(emptyList<Routine>(), sweep(listOf(old), monday, tuesday))
        // Sem dia guardado, começa a contar hoje.
        assertEquals(listOf(old), sweep(listOf(old), null, monday))
    }

    @Test
    fun offRoutinesStay() {
        val off = once.copy(active = false)
        assertEquals(listOf(off), sweep(listOf(off), tuesday, wednesday))
    }

    @Test
    fun phoneOffAtMidnightCatchesUpLater() {
        assertEquals(emptyList<Routine>(), sweep(listOf(once), monday, wednesday.plusDays(5)))
    }

    @Test
    fun editedOrTurnedOnAgainCountsFromThen() {
        // Editada na terça às 20:00 (a âncora muda): passa a acordar na quarta.
        val edited = once.copy(anchorMillis = millis(tuesday.atTime(20, 0)))
        assertEquals(listOf(edited), sweep(listOf(edited), tuesday, wednesday))
        assertEquals(emptyList<Routine>(), sweep(listOf(edited), wednesday, wednesday.plusDays(1)))
    }

    @Test
    fun clockMovedBackRemovesNothingAndStartsOver() {
        assertEquals(listOf(once), sweep(listOf(once), wednesday.plusDays(30), tuesday))
        assertEquals(emptyList<Routine>(), sweep(listOf(once), tuesday, wednesday))
    }

    @Test
    fun usesTheDayInTheCurrentTimeZone() {
        // 22:00 de segunda em Lisboa já são 07:00 de terça em Tóquio: a hora de acordar lá é na quarta.
        val tokyo = ZoneId.of("Asia/Tokyo")
        assertEquals(wednesday, once.onceWake(tokyo).toLocalDate())
        assertEquals(listOf(once), sweep(listOf(once), tuesday, wednesday, tokyo))
        assertEquals(emptyList<Routine>(), sweep(listOf(once), wednesday, wednesday.plusDays(1), tokyo))
    }

    @Test
    fun theDayItWokeStillHasItsWakeTime() {
        // O "Rate your sleep" e a água de terça continuam a ver a hora de acordar.
        val kept = sweep(listOf(once), monday, tuesday)!!
        assertEquals(tuesday.atTime(7, 0), trackingDayStart(kept, tuesday, lisbon))
    }
}
