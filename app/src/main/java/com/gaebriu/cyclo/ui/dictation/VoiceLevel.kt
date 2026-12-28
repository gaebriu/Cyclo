package com.gaebriu.cyclo.ui.dictation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import kotlin.math.exp
import kotlin.math.sin

/** Do volume do reconhecedor de voz (dB, de −2 em silêncio a 10 a falar alto) para 0 a 1. */
internal fun voiceLevel(rmsDb: Float): Float = ((rmsDb - SilenceDb) / (LoudDb - SilenceDb)).coerceIn(0f, 1f)

/** Um passo de [seconds] do nível à vista em direção ao [goal]: sobe em [attack] segundos e desce em [release]. */
internal fun followVoice(current: Float, goal: Float, seconds: Float, attack: Float = AttackS, release: Float = ReleaseS): Float =
    goal + (current - goal) * exp(-seconds / if (goal > current) attack else release)

/**
 * A voz a mexer a caixa que ouve (Cyclo 3.4.4): um só relógio e um só nível para a luz e para as
 * barras do ícone, por isso parecem uma coisa só. O microfone dá umas leituras por segundo; entre elas
 * é o relógio de fotogramas que leva os valores até lá. Ler só ao desenhar ([time] muda a cada
 * fotograma e traz tudo o resto com ele).
 */
@Stable
internal class VoiceMotion {
    /** Segundos desde que começou a ouvir. */
    var time by mutableFloatStateOf(0f)
        private set

    /** A voz, de 0 a 1. */
    var level = 0f
        private set

    /** De 0 (parado) a 1 (a ouvir): a respiração muito lenta do silêncio. */
    var idle = 0f
        private set

    /** A altura de cada barra, de 0 (em baixo) a 1 (a do Figma). */
    val bars = FloatArray(BarWeights.size)

    /** Avança [seconds]. Devolve se ainda há movimento. */
    fun step(seconds: Float, active: Boolean, volume: Float, wanders: Boolean): Boolean {
        val goal = if (active) volume else 0f
        level = followVoice(level, goal, seconds)
        idle = followVoice(idle, if (active && wanders) 1f else 0f, seconds, attack = 0.6f, release = 0.4f)
        val now = time + seconds
        for (i in bars.indices) {
            // O reconhecedor só dá um volume, sem frequências: cada barra tem o seu peso, o seu atraso e
            // uma oscilação própria, que só se nota com voz.
            val sway = 1f - BarSway * (0.5f + 0.5f * sin(now * BarSpeeds[i] + i * 1.7f))
            val quiet = IdleHeight * idle * (0.5f + 0.5f * sin(now * 1.3f + i * 0.9f))
            bars[i] = followVoice(bars[i], maxOf(goal * BarWeights[i] * sway, quiet), seconds, BarAttackS[i], BarReleaseS[i])
        }
        time = now
        return active || level > StillStep || idle > StillStep || bars.any { it > StillStep }
    }

    private companion object {
        val BarWeights = floatArrayOf(0.9f, 1f, 0.94f, 0.98f, 0.86f)
        val BarSpeeds = floatArrayOf(9.1f, 7.3f, 6.1f, 8.2f, 10.4f)
        val BarAttackS = floatArrayOf(0.1f, 0.07f, 0.05f, 0.08f, 0.12f)
        val BarReleaseS = floatArrayOf(0.2f, 0.26f, 0.3f, 0.24f, 0.18f)
        const val BarSway = 0.42f
        const val IdleHeight = 0.07f
        const val StillStep = 0.002f
    }
}

/** O [VoiceMotion] de uma caixa: só gasta fotogramas enquanto ouve e até tudo assentar. */
@Composable
internal fun rememberVoiceMotion(active: Boolean, volume: () -> Float): VoiceMotion {
    val motion = remember { VoiceMotion() }
    val latestVolume by rememberUpdatedState(volume)
    val wanders by rememberUpdatedState(LocalVisualEffects.current.animationsEnabled)
    LaunchedEffect(active) {
        var last = withFrameNanos { it }
        var moving = true
        while (moving) {
            withFrameNanos { now ->
                moving = motion.step(((now - last) / 1_000_000_000f).coerceAtMost(MaxStepS), active, latestVolume(), wanders)
                last = now
            }
        }
    }
    return motion
}

/** Abaixo disto é o ruído do quarto; a partir de [LoudDb], o máximo. */
private const val SilenceDb = 1f
private const val LoudDb = 9f

/** Os tempos (s) da subida e da descida. */
private const val AttackS = 0.06f
private const val ReleaseS = 0.28f

/** Um fotograma perdido não faz saltar a luz. */
private const val MaxStepS = 0.05f
