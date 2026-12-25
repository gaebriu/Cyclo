package com.gaebriu.cyclo.reminder

import android.content.Context
import android.os.SystemClock
import com.gaebriu.cyclo.data.CycloData
import com.gaebriu.cyclo.data.AutoBackup
import com.gaebriu.cyclo.data.CycloRepository
import com.gaebriu.cyclo.widget.BedtimeWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Mantém os lembretes e os widgets em dia com os dados, enquanto o processo da app existe (fica no
 * Application, não num ecrã). Fora disso, o próprio alarme e os eventos do sistema tratam do resto.
 *
 * Espera que a escrita assente antes de recalcular (debounce adaptativo): uma mudança isolada
 * espera [SettleMs]; mudanças seguidas (ex.: vários cafés, o medidor a ser arrastado) esperam
 * [BurstSettleMs] desde a última, e cada mudança nova recomeça a espera. Assim o widget só anima
 * uma vez, para a hora final.
 */
object CycloSync {
    private const val SettleMs = 900L
    private const val BurstSettleMs = 1800L
    private const val BurstGapMs = 2500L
    private const val StartupDelayMs = 1500L

    private var started = false

    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        BedtimeReminder.ensureChannel(app)
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            runCatching { CycloRepository(app).sweepOneTime() }
            var lastChange = 0L
            var first = true
            CycloRepository(app).data
                .distinctUntilChanged()
                .collectLatest { data ->
                    val now = SystemClock.elapsedRealtime()
                    val gap = now - lastChange
                    lastChange = now
                    // Cyclo 3.1 (desempenho): a primeira vez espera que o primeiro ecrã da app apareça
                    // (redesenhar os widgets competia com ele pelo CPU no arranque).
                    delay(if (first) StartupDelayMs else if (gap < BurstGapMs) BurstSettleMs else SettleMs)
                    apply(app, data, animateWidgets = !first)
                    // Cyclo 3.2.2: qualquer mudança guardada vai para a cópia automática (não no apply(),
                    // que os alarmes também chamam sem nada ter mudado).
                    if (data.autoBackup) AutoBackup.dataChanged(app)
                    first = false
                }
        }
    }

    /** Volta a desenhar os widgets e a agendar o lembrete com os dados guardados (fora da thread principal). */
    fun refresh(context: Context) {
        val app = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            runCatching {
                val repository = CycloRepository(app)
                repository.sweepOneTime()
                apply(app, repository.data.first(), animateWidgets = false)
            }
        }
    }

    /** A língua mudou: o canal das notificações e os widgets passam a ter os textos novos. */
    fun languageChanged(context: Context, data: CycloData) {
        runCatching { BedtimeReminder.ensureChannel(context) }
        apply(context, data, animateWidgets = false)
    }

    /**
     * Reagenda os lembretes ("Bedtime", "Log sleep" e "Hydration") e a cópia automática de 12 em 12
     * horas, e atualiza os widgets com estes dados.
     */
    fun apply(context: Context, data: CycloData, animateWidgets: Boolean) {
        runCatching { BedtimeReminder.reschedule(context, data) }
        runCatching { LogSleepReminder.reschedule(context, data) }
        runCatching { HydrationReminder.reschedule(context, data) }
        runCatching { AutoBackup.schedule(context, data) }
        runCatching { BedtimeWidgets.updateAll(context, data, animate = animateWidgets) }
    }
}
