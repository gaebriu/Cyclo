package com.gaebriu.cyclo.data

import com.gaebriu.cyclo.ui.routine.RepeatOption
import java.time.LocalDate
import java.time.ZoneId

/**
 * "Remove one-time routines" (Cyclo 3.4.2): o que fica na primeira atualização de [today].
 *
 * Uma "Only once" fica até acabar o dia em que acordou: o "Rate your sleep" e a janela da água desse
 * dia ainda precisam dela ([wakeOn]). As desligadas ficam sempre.
 *
 * [checkedDay] é o último dia já tratado (ligar a opção ou repor uma cópia marca o próprio dia). Só se
 * tira alguma coisa quando o dia muda, por isso ligar a opção nunca apaga nada nesse momento. Com o
 * relógio a andar para trás, recomeça a contar de [today].
 *
 * @return as rotinas que ficam, ou null se hoje não há nada a fazer.
 */
fun oneTimeSweep(routines: List<Routine>, checkedDay: LocalDate?, today: LocalDate, zone: ZoneId): List<Routine>? = when {
    checkedDay == today -> null
    checkedDay == null || checkedDay.isAfter(today) -> routines
    else -> routines.filterNot {
        it.active && it.repeat == RepeatOption.JustOnce && it.onceWake(zone).toLocalDate().isBefore(today)
    }
}
