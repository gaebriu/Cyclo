package com.gaebriu.cyclo.ui.effects

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.view.FrameMetrics
import android.view.Window
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.gaebriu.cyclo.data.SlowRendering

/** Se a poupança de bateria do telemóvel está ligada, a seguir o sistema enquanto a app está aberta. */
@Composable
fun rememberPowerSaveMode(): State<Boolean> {
    val context = LocalContext.current.applicationContext
    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    val state = remember(power) { mutableStateOf(power.isPowerSaveMode) }
    DisposableEffect(power) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                state.value = power.isPowerSaveMode
            }
        }
        // Só o sistema envia este aviso.
        context.registerReceiver(receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), Context.RECEIVER_NOT_EXPORTED)
        // Pode ter mudado entre a primeira leitura e o registo.
        state.value = power.isPowerSaveMode
        onDispose { context.unregisterReceiver(receiver) }
    }
    return state
}

/**
 * Dá a [slow] o tempo de cada fotograma da janela, com a app à frente e [enabled], até haver um
 * veredicto. É o FrameMetrics do próprio Android: os tempos já existem e chegam noutra thread, nada
 * corre na principal. O JankStats (androidx.metrics) usa isto mesmo no Android 12+, mas deixa a GPU
 * fora das contas, que é onde os desfoques das texturas avançadas pesam.
 */
@Composable
fun MeasureRendering(slow: SlowRendering, enabled: Boolean) {
    val verdict by slow.verdict.collectAsState()
    val window = LocalActivity.current?.window
    if (!enabled || verdict != null || window == null) return
    LifecycleResumeEffect(window, slow) {
        val thread = HandlerThread("CycloFrameMetrics").apply { start() }
        val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
            if (metrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 0L) {
                slow.frame(
                    startNs = metrics.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP),
                    totalNs = metrics.getMetric(FrameMetrics.TOTAL_DURATION),
                    deadlineNs = metrics.getMetric(FrameMetrics.DEADLINE),
                )
            }
        }
        slow.begin()
        window.addOnFrameMetricsAvailableListener(listener, Handler(thread.looper))
        onPauseOrDispose {
            window.removeOnFrameMetricsAvailableListener(listener)
            thread.quitSafely()
        }
    }
}
