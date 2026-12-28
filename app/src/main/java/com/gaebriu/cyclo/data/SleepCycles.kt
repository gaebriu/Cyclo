package com.gaebriu.cyclo.data

import java.time.LocalTime

/** Um ciclo de sono dura cerca de 90 minutos (Introduction 1). */
const val SleepCycleMinutes = 90L

/** Tempo médio que se demora a adormecer, somado antes do primeiro ciclo. */
const val FallAsleepMinutes = 15L

/**
 * Uma hora para ir dormir, e quantos ciclos completos dá até à hora de acordar.
 *
 * @property belowMinimum dá menos ciclos do que o mínimo da idade ([BedtimeEngine.targetCycles]): o Feed e
 *                        o Wake Time Widget mostram-na esbatida, como uma rotina desligada.
 */
data class Bedtime(val time: LocalTime, val cycles: Int, val belowMinimum: Boolean = false)

/**
 * As horas a que se deve adormecer para acordar no fim de um ciclo, da mais cedo (6 ciclos) à mais
 * tarde (1 ciclo): hora de acordar − n × 90 min − 15 min. Para as 06:00 dá 20:45, 22:15, 23:45,
 * 01:15, 02:45 e 04:15, como no Figma.
 *
 * @param fallAsleepMinutes o "Time to fall asleep" das definições (15 de omissão).
 * @param age a idade, para marcar as horas abaixo do mínimo dela (null = adulto).
 */
fun bedtimesFor(wakeHour: Int, wakeMinute: Int, fallAsleepMinutes: Long = FallAsleepMinutes, age: Int? = null): List<Bedtime> {
    val minimum = BedtimeEngine.targetCycles(age)
    val wake = LocalTime.of(wakeHour, wakeMinute)
    return (6 downTo 1).map { cycles ->
        Bedtime(wake.minusMinutes(cycles * SleepCycleMinutes + fallAsleepMinutes), cycles, belowMinimum = cycles < minimum)
    }
}
