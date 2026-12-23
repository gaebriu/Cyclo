package com.gaebriu.cyclo.ui.dictation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlin.math.abs
import kotlin.math.exp
import kotlinx.coroutines.flow.first

/** Do volume do reconhecedor de voz (dB, de −2 em silêncio a 10 a falar alto) para 0 a 1. */
internal fun voiceLevel(rmsDb: Float): Float = ((rmsDb - SilenceDb) / (LoudDb - SilenceDb)).coerceIn(0f, 1f)

/** Um passo de [seconds] do nível à vista em direção ao [goal]: sobe depressa e desce devagar. */
internal fun followVoice(current: Float, goal: Float, seconds: Float): Float {
    val time = if (goal > current) AttackS else ReleaseS
    return goal + (current - goal) * exp(-seconds / time)
}

/**
 * O nível da voz à vista, suave: o microfone só dá umas leituras por segundo ([target]), e entre elas
 * é um relógio de fotogramas que leva o valor até lá. Chegado, espera sem trabalho pela leitura
 * seguinte; diferenças que não se veem ([VisibleStep]) não acordam nada. Ler só ao desenhar.
 */
@Composable
internal fun rememberVoiceLevel(active: Boolean, target: () -> Float): State<Float> {
    val level = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(active) {
        val goal = { if (active) target() else 0f }
        while (true) {
            snapshotFlow(goal).first { abs(it - level.floatValue) >= VisibleStep }
            var last = withFrameNanos { it }
            while (abs(goal() - level.floatValue) >= VisibleStep) {
                withFrameNanos { now ->
                    level.floatValue = followVoice(level.floatValue, goal(), (now - last) / 1_000_000_000f)
                    last = now
                }
            }
        }
    }
    return level
}

/** Abaixo disto é o ruído do quarto; a partir de [LoudDb], o máximo. */
private const val SilenceDb = 1f
private const val LoudDb = 9f

/** Os tempos (s) da subida e da descida. */
private const val AttackS = 0.06f
private const val ReleaseS = 0.28f

/** Um centésimo do caminho: 0,06 % de cor e 0,02 de desfoque, abaixo do que se vê. */
private const val VisibleStep = 0.01f
