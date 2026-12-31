package com.gaebriu.cyclo.data

import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** O que o widget "Time to rest" mostra (Cyclo 3.4.5, 8207:65). */
sealed interface TimeToRest {
    /** Está na hora de acordar: a saudação, durante [RestPlan.GreetingTime]. */
    data object WakeUp : TimeToRest

    data object NoRoutines : TimeToRest

    /** Há rotinas, mas todas desligadas ou só "Only once" que já passaram. */
    data object NoWake : TimeToRest

    data object MoreThanADay : TimeToRest

    /** Faltam [total] minutos (1 a 1440). */
    data class Left(val total: Int) : TimeToRest {
        val hours get() = total / 60
        val minutes get() = total % 60

        /** Quantos ciclos inteiros ainda cabem; null quando passam dos [MaxCycles] que as barras mostram. */
        val cycles: Int? get() = (total / BedtimeEngine.CycleMinutes).takeIf { it <= MaxCycles }
    }

    companion object {
        const val MaxCycles = 6
    }
}

/**
 * As horas de acordar de que o widget "Time to rest" precisa, calculadas uma vez ([of]) e guardadas: a cada
 * minuto só se faz a conta ([at]), sem ler os dados da app. São [Instant]: na noite em que a hora muda, o tempo
 * que falta é o que passa mesmo.
 *
 * @property woke a última hora de acordar, se foi há menos de [GreetingTime].
 * @property wake a próxima, entre todas as rotinas ligadas.
 */
data class RestPlan(val hasRoutines: Boolean, val woke: Instant?, val wake: Instant?) {
    /** A [wake] já passou: é preciso calcular tudo outra vez. */
    fun isOver(now: Instant): Boolean = wake != null && !now.isBefore(wake)

    fun at(now: Instant): TimeToRest {
        if (woke != null && !now.isBefore(woke) && now.isBefore(woke + GreetingTime)) return TimeToRest.WakeUp
        if (wake == null) return if (hasRoutines) TimeToRest.NoWake else TimeToRest.NoRoutines
        // Conta a partir do minuto que o relógio mostra: às 22:30:20 ainda faltam 7 h 30 para as 06:00.
        val minutes = Duration.between(now.truncatedTo(ChronoUnit.MINUTES), wake).toMinutes()
        return if (minutes > DayMinutes) TimeToRest.MoreThanADay else TimeToRest.Left(minutes.toInt().coerceAtLeast(1))
    }

    /** Quando o widget volta a mudar; null = nunca (nenhuma hora de acordar). */
    fun nextChange(now: Instant): Instant? = when (at(now)) {
        TimeToRest.NoRoutines, TimeToRest.NoWake -> null
        TimeToRest.MoreThanADay -> wake?.minus(DayMinutes, ChronoUnit.MINUTES)
        else -> now.truncatedTo(ChronoUnit.MINUTES).plus(1, ChronoUnit.MINUTES)
    }

    companion object {
        val GreetingTime: Duration = Duration.ofMinutes(15)
        private const val DayMinutes = 24 * 60L

        fun of(routines: List<Routine>, now: Instant, zone: ZoneId): RestPlan {
            // Desde a véspera: a hora que se repete no outono pode já ter passado e ainda estar para vir no relógio.
            val from = LocalDateTime.ofInstant(now, zone).minusDays(1)
            val wakes = routines.flatMap { routine ->
                BedtimeEngine.upcomingWakes(routine, from, 4, zone).map { routine to it.atZone(zone).toInstant() }
            }
            return RestPlan(
                hasRoutines = routines.isNotEmpty(),
                // Só conta se a rotina já estava guardada e ligada quando chegou a hora.
                woke = wakes
                    .filter { (routine, wake) -> !wake.isAfter(now) && wake + GreetingTime > now && wake.toEpochMilli() > routine.anchorMillis }
                    .maxOfOrNull { it.second },
                wake = wakes.map { it.second }.filter { it > now }.minOrNull(),
            )
        }
    }
}
