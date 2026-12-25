package com.gaebriu.cyclo.reminder

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import com.gaebriu.cyclo.data.Routine

/**
 * "Add to clock app" (Cyclo 3.2.9, action-menu-from-more-b-in-routine): envia a rotina para a app de
 * relógio do aparelho como um alarme à hora de acordar, com o nome da rotina e os dias dela (uma
 * "Only once" vai sem dias: um alarme só). A app de relógio é que o cria: o Cyclo não sabe se ficou
 * mesmo guardado, por isso a mensagem diz "enviado", nunca "adicionado".
 */
object ClockApp {
    enum class Result { Sent, Missing, Failed }

    /** O pedido à app de relógio: o da app e o do botão do Routine Widget (Cyclo 3.4.2). */
    internal fun intent(routine: Routine): Intent {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, routine.wakeHour)
            .putExtra(AlarmClock.EXTRA_MINUTES, routine.wakeMinute)
            .putExtra(AlarmClock.EXTRA_MESSAGE, routine.name)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        alarmDays(routine.repeatMask)?.let { intent.putExtra(AlarmClock.EXTRA_DAYS, it) }
        return intent
    }

    fun send(context: Context, routine: Routine): Result {
        val intent = intent(routine)
        if (intent.resolveActivity(context.packageManager) == null) return Result.Missing
        return try {
            context.startActivity(intent)
            Result.Sent
        } catch (e: ActivityNotFoundException) {
            Result.Missing
        } catch (e: SecurityException) {
            Result.Failed
        }
    }

    /** Os dias da máscara (bit 0 = domingo) nas constantes do Calendar (domingo = 1); null = só uma vez. */
    internal fun alarmDays(mask: Int): ArrayList<Int>? =
        if (mask == 0) null else (0..6).filterTo(ArrayList()) { mask and (1 shl it) != 0 }.mapTo(ArrayList()) { it + 1 }
}
