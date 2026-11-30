package com.gaebriu.cyclo.ui.main

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.gaebriu.cyclo.R
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/**
 * Cores do brilho do topo do Feed, das rotinas guardadas e da Tracking, conforme a hora do
 * aparelho: [top] na metade de cima da elipse e [base] em baixo. A [base] também pinta a sombra do
 * wake-time-container e o "fx blur type 01 (base)" do sleep-evaluation-prompt (no Figma, das
 * 11:30 às 15:30, é #5FA2DB).
 */
@Immutable
data class SkyColors(val top: Color, val base: Color)

/** Onde começa cada faixa do brilho, em minutos do dia (ver [skyColorsAt]). */
private val SkyStarts = intArrayOf(0, 4 * 60, 5 * 60 + 30, 7 * 60, 9 * 60, 11 * 60 + 30, 14 * 60, 16 * 60 + 30, 19 * 60, 21 * 60)

/** Onde começa cada saudação do Feed, em minutos do dia (ver [greetingAt]). */
private val GreetingStarts = intArrayOf(5 * 60, 12 * 60, 18 * 60)

/**
 * As faixas horárias (Cyclo 3.2.7, escolhidas pelo utilizador), cada uma de [início, fim[, com os
 * gradientes "Japanese gradient vol 1" adaptados à paleta da app (topo escuro puxado para o índigo
 * do Accent, base ao nível das cores Mood).
 */
fun skyColorsAt(hour: Int, minute: Int): SkyColors = when (hour * 60 + minute) {
    in 0 until 4 * 60 -> SkyColors(Color(0xFF04051A), Color(0xFF1B155B)) // Star River (noite funda)
    in 4 * 60 until 5 * 60 + 30 -> SkyColors(Color(0xFF0F0537), Color(0xFF824892)) // Violet Daybreak
    in 5 * 60 + 30 until 7 * 60 -> SkyColors(Color(0xFF300C3A), Color(0xFFD17F6F)) // Peach Sunrise
    in 7 * 60 until 9 * 60 -> SkyColors(Color(0xFF3F1540), Color(0xFF5CAFA9)) // Sakura Pond
    in 9 * 60 until 11 * 60 + 30 -> SkyColors(Color(0xFF213566), Color(0xFF67A8CA)) // Lagoon Morning
    in 11 * 60 + 30 until 14 * 60 -> SkyColors(Color(0xFF541B36), Color(0xFFD99E52)) // Sunflower Noon
    in 14 * 60 until 16 * 60 + 30 -> SkyColors(Color(0xFF003A44), Color(0xFF88B27E)) // Bamboo Light
    in 16 * 60 + 30 until 19 * 60 -> SkyColors(Color(0xFF431238), Color(0xFFD47C73)) // Camellia Dusk
    in 19 * 60 until 21 * 60 -> SkyColors(Color(0xFF251144), Color(0xFFAF578B)) // Orchid Twilight
    else -> SkyColors(Color(0xFF0C0F26), Color(0xFF645A8E)) // Star River, 21:00–00:00
}

/** A saudação do header-greetings do Feed: manhã 5–11 h, tarde 12–17 h, noite 18–4 h. */
@StringRes
fun greetingAt(hour: Int): Int = when (hour) {
    in 5..11 -> R.string.feed_greeting_morning
    in 12..17 -> R.string.feed_greeting_afternoon
    else -> R.string.feed_greeting_evening
}

/** A fase do dia que o Feed e as rotinas guardadas mostram: as cores do brilho e a saudação. */
@Immutable
data class DayPhase(val sky: SkyColors, @StringRes val greeting: Int)

fun dayPhaseAt(time: LocalDateTime): DayPhase = DayPhase(skyColorsAt(time.hour, time.minute), greetingAt(time.hour))

/**
 * O próximo momento em que a fase do dia muda depois de [now]: a próxima fronteira das faixas do
 * brilho ou da saudação (00:00, 04:00, 05:00, 05:30, 07:00, 09:00, 11:30, 12:00, 14:00, 16:30, 18:00,
 * 19:00, 21:00).
 */
fun nextDayPhaseChange(now: ZonedDateTime): ZonedDateTime {
    val minute = now.hour * 60 + now.minute
    val next = (SkyStarts + GreetingStarts).filter { it > minute }.minOrNull()
    // Na hora do relógio (LocalDateTime): num dia de mudança de hora, somar minutos a um ZonedDateTime
    // contava a hora que saltou e chegava uma hora depois.
    val day = now.toLocalDate().atStartOfDay()
    val at = if (next != null) day.plusMinutes(next.toLong()) else day.plusDays(1).plusMinutes((SkyStarts + GreetingStarts).min().toLong())
    return at.atZone(now.zone)
}

/**
 * A fase do dia (Cyclo 3.2.2), sem perguntar as horas a cada instante: calcula-se a fase de agora e
 * espera-se UMA vez pela próxima fronteira ([nextDayPhaseChange]); lá, calcula-se a seguinte. Só com a
 * app à vista; ao voltar (desbloquear, regressar de outra app) e quando o relógio, o fuso ou a data
 * mudam no sistema, recalcula-se logo.
 */
@Composable
fun rememberDayPhase(): State<DayPhase> = rememberTimeDriven { now -> dayPhaseAt(now.toLocalDateTime()) to nextDayPhaseChange(now) }

/**
 * A hora atual, ao minuto: o HH:mm do header-small e as contas do Feed (horas para dormir, o dia da
 * Cyclo) precisam dela minuto a minuto. Como a fase do dia, só corre com a app à vista e acerta-se logo
 * ao voltar e quando o relógio ou o fuso mudam (antes contava em segundo plano e, depois de o telemóvel
 * dormir, podia mostrar a hora antiga até um minuto depois de desbloquear).
 */
@Composable
fun rememberMinuteClock(): State<LocalDateTime> = rememberTimeDriven { now ->
    val minute = now.truncatedTo(ChronoUnit.MINUTES)
    minute.toLocalDateTime() to minute.plusMinutes(1)
}

/** Mudanças de hora vindas do sistema: o utilizador acertou o relógio, mudou o fuso ou a data mudou. */
private fun timeChanges() = IntentFilter().apply {
    addAction(Intent.ACTION_TIME_CHANGED)
    addAction(Intent.ACTION_TIMEZONE_CHANGED)
    addAction(Intent.ACTION_DATE_CHANGED)
}

/**
 * Um valor que depende da hora: [compute] dá o valor de agora e quando volta a mudar. Enquanto a app
 * está à vista (STARTED), espera só por esse momento ou por uma mudança de hora no sistema; fora de
 * vista não corre nada. A espera conta em tempo de funcionamento (pára quando o telemóvel dorme): o
 * recomeço ao voltar à vista corrige isso.
 */
@Composable
private fun <T> rememberTimeDriven(compute: (ZonedDateTime) -> Pair<T, ZonedDateTime>): State<T> {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val initial = remember { compute(ZonedDateTime.now()).first }
    return produceState(initial, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val changed = Channel<Unit>(Channel.CONFLATED)
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    changed.trySend(Unit)
                }
            }
            context.registerReceiver(receiver, timeChanges(), Context.RECEIVER_NOT_EXPORTED)
            try {
                while (true) {
                    val now = ZonedDateTime.now()
                    val (current, next) = compute(now)
                    value = current
                    val wait = Duration.between(now, next).toMillis().coerceAtLeast(1L)
                    withTimeoutOrNull(wait) { changed.receive() }
                }
            } finally {
                context.unregisterReceiver(receiver)
            }
        }
    }
}
