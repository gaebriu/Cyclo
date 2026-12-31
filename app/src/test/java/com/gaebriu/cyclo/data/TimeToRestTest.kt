package com.gaebriu.cyclo.data

import com.gaebriu.cyclo.data.TimeToRest.Left
import com.gaebriu.cyclo.ui.routine.RepeatOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class TimeToRestTest {
    private val zone = ZoneId.of("Europe/Lisbon")

    /** Uma segunda-feira. */
    private val day = LocalDate.of(2026, 11, 2)
    private val old = instant(day.minusDays(30).atTime(12, 0))

    private fun instant(time: LocalDateTime): Instant = time.atZone(zone).toInstant()

    private fun routine(
        hour: Int,
        minute: Int = 0,
        repeat: RepeatOption = RepeatOption.Everyday,
        active: Boolean = true,
        anchor: Instant = old,
        days: Int = 0,
    ) = Routine(hour * 60L + minute, "R", hour, minute, repeat, days, active, anchor.toEpochMilli())

    private fun plan(now: LocalDateTime, vararg routines: Routine) = RestPlan.of(routines.toList(), instant(now), zone)
    private fun at(now: LocalDateTime, vararg routines: Routine) = plan(now, *routines).at(instant(now))

    @Test
    fun `7 h 30 sao 5 ciclos`() {
        val left = at(day.atTime(22, 30), routine(6)) as Left
        assertEquals(listOf(7, 30, 5), listOf(left.hours, left.minutes, left.cycles))
    }

    @Test
    fun `conta a partir do minuto que o relogio mostra`() {
        assertEquals(Left(450), at(day.atTime(22, 30, 20), routine(6)))
        assertEquals(Left(450), at(day.atTime(22, 30, 59), routine(6)))
        assertEquals(Left(1), at(day.atTime(5, 59, 59), routine(6)))
    }

    @Test
    fun `os ciclos arredondam para baixo e acima de 6 desaparecem`() {
        fun cycles(minutes: Long) = (at(day.plusDays(1).atTime(6, 0).minusMinutes(minutes), routine(6)) as Left).cycles
        assertEquals(0, cycles(89))
        assertEquals(1, cycles(90))
        assertEquals(6, cycles(10 * 60 + 29))
        assertNull(cycles(10 * 60 + 30))
    }

    @Test
    fun `24 horas certas ainda se dizem, mais um minuto ja nao`() {
        val friday = routine(6, repeat = RepeatOption.SelectedDays, days = 1 shl 5)
        val dayBefore = day.plusDays(3).atTime(6, 0)
        assertEquals(Left(24 * 60), at(dayBefore, friday))
        assertEquals(TimeToRest.MoreThanADay, at(dayBefore.minusMinutes(1), friday))
        // Às 05:59:59 o relógio mostra 05:59.
        assertEquals(TimeToRest.MoreThanADay, at(dayBefore.minusSeconds(1), friday))
        assertEquals(instant(dayBefore), plan(day.atTime(12, 0), friday).nextChange(instant(day.atTime(12, 0))))
    }

    @Test
    fun `a primeira a acordar manda, seja de que rotina for`() {
        assertEquals(Left(60), at(day.atTime(5, 0), routine(8), routine(6), routine(5, 30, active = false)))
    }

    @Test
    fun `a saudacao dura 15 minutos e depois vem a hora seguinte`() {
        assertEquals(TimeToRest.WakeUp, at(day.atTime(6, 0), routine(6)))
        assertEquals(TimeToRest.WakeUp, at(day.atTime(6, 14, 59), routine(6)))
        assertEquals(Left(23 * 60 + 45), at(day.atTime(6, 15), routine(6)))
        // Uma "Only once" também dá os bons dias, e depois não vai acordar mais ninguém.
        val once = routine(6, repeat = RepeatOption.JustOnce, anchor = instant(day.minusDays(1).atTime(22, 0)))
        assertEquals(TimeToRest.WakeUp, at(day.atTime(6, 5), once))
        assertEquals(TimeToRest.NoWake, at(day.atTime(6, 15), once))
    }

    @Test
    fun `com outra rotina logo a seguir a saudacao continua ate 15 minutos depois dela`() {
        val two = arrayOf(routine(6), routine(6, 10))
        for (minute in 0..24) assertEquals("06:$minute", TimeToRest.WakeUp, at(day.atTime(6, minute), *two))
        assertEquals(Left(23 * 60 + 35), at(day.atTime(6, 25), *two))
    }

    @Test
    fun `sem saudacao para uma rotina guardada ou ligada depois da hora`() {
        assertEquals(Left(23 * 60 + 54), at(day.atTime(6, 6), routine(6, anchor = instant(day.atTime(6, 5)))))
        assertEquals(TimeToRest.NoWake, at(day.atTime(6, 6), routine(6, active = false)))
    }

    @Test
    fun `sem rotinas e sem nenhuma que va acordar`() {
        val now = day.atTime(12, 0)
        assertEquals(TimeToRest.NoRoutines, at(now))
        assertEquals(TimeToRest.NoWake, at(now, routine(6, active = false)))
        assertNull(plan(now).nextChange(instant(now)))
        assertNull(plan(now, routine(6, active = false)).nextChange(instant(now)))
    }

    @Test
    fun `na noite em que a hora adianta falta menos uma hora`() {
        // 29/03/2026: à 01:00 passa a ser 02:00.
        val night = LocalDate.of(2026, 3, 28)
        assertEquals(Left(6 * 60 + 30), at(night.atTime(22, 30), routine(6)))
        assertEquals(Left(4 * 60), at(night.plusDays(1).atTime(2, 0), routine(6)))
    }

    @Test
    fun `na noite em que a hora atrasa falta mais uma hora`() {
        // 25/10/2026: às 02:00 volta a ser 01:00.
        val night = LocalDate.of(2026, 10, 24)
        assertEquals(Left(8 * 60 + 30), at(night.atTime(22, 30), routine(6)))
        // 01:10 pela segunda vez: a das 01:30 já tocou, não falta nem um tempo negativo nem 20 minutos.
        val again = night.plusDays(1).atTime(1, 10).atZone(zone).withLaterOffsetAtOverlap().toInstant()
        val plan = RestPlan.of(listOf(routine(1, 30)), again, zone)
        assertEquals(instant(night.plusDays(2).atTime(1, 30)), plan.wake)
        assertEquals(TimeToRest.MoreThanADay, plan.at(again))
    }

    @Test
    fun `o alarme vai sempre para o minuto seguinte enquanto ha o que mudar`() {
        val now = day.atTime(22, 30, 20)
        assertEquals(instant(day.atTime(22, 31)), plan(now, routine(6)).nextChange(instant(now)))
        val awake = day.atTime(6, 3, 1)
        assertEquals(instant(day.atTime(6, 4)), plan(awake, routine(6)).nextChange(instant(awake)))
    }

    /** Um dia inteiro ao minuto com o plano guardado: só se refaz quando a hora de acordar passa. */
    @Test
    fun `o plano guardado da sempre o mesmo que calcular de novo`() {
        val routines = listOf(routine(6), routine(6, 10), routine(14, repeat = RepeatOption.DuringWeekend))
        for (start in listOf(day, LocalDate.of(2026, 3, 28), LocalDate.of(2026, 10, 24))) {
            var now = instant(start.atTime(0, 0))
            val end = now + Duration.ofHours(50)
            var kept = RestPlan.of(routines, now, zone)
            while (now < end) {
                if (kept.isOver(now)) kept = RestPlan.of(routines, now, zone)
                assertEquals("$now", RestPlan.of(routines, now, zone).at(now), kept.at(now))
                val next = kept.nextChange(now)!!
                assertTrue(next > now)
                now = next
            }
        }
        assertFalse(RestPlan(true, null, null).isOver(old))
    }
}
