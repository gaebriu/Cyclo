package com.gaebriu.cyclo.ui.screens

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.MotionDurationScale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext

/**
 * A posição das páginas da introdução: um só valor contínuo (2 = o Introduction 2 no sítio) que o
 * dedo, a mola e o voltar do sistema escrevem, sem passagens de um valor para outro.
 *
 * Porque não um Animatable: parar e escrever nele suspende, e a mola só começava um ou dois
 * fotogramas depois de o dedo largar. Aqui o dedo escreve logo e a mola parte do valor e da velocidade
 * atuais, já a andar no fotograma seguinte ao do dedo.
 */
@Stable
internal class PagePosition(initial: Float, private val scope: CoroutineScope) {
    var value by mutableFloatStateOf(initial)
        private set

    /** Páginas por segundo. Só a mola a mexe; com o dedo é 0 (a dele chega ao largar). */
    var velocity = 0f
        private set

    /** O dedo tem as páginas. */
    var dragging by mutableStateOf(false)
        private set

    /** A mola está a andar. */
    var running by mutableStateOf(false)
        private set

    private var job: Job? = null

    /** O dedo (ou o voltar do sistema) pega nas páginas onde elas estiverem. */
    fun grab() {
        job?.cancel()
        running = false
        velocity = 0f
        dragging = true
    }

    fun moveTo(position: Float) {
        value = position
    }

    /** Larga: a mola leva a posição até [target], a partir de [from] páginas/s. */
    fun springTo(target: Float, spring: FiniteAnimationSpec<Float>, from: Float = velocity) {
        job?.cancel()
        dragging = false
        running = true
        velocity = from
        val animation = TargetBasedAnimation(spring, Float.VectorConverter, value, target, from)
        val released = System.nanoTime()
        job = scope.launch {
            val scale = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
            var start = Long.MIN_VALUE
            // Sem animações no sistema a escala é 0: salta para o fim, como as outras.
            while (scale > 0f) {
                val done = withFrameNanos { now ->
                    // O primeiro fotograma já anda o tempo que passou desde que o dedo largou.
                    if (start == Long.MIN_VALUE) start = now - (now - released).coerceIn(0L, MaxFirstStepNs)
                    val time = ((now - start) / scale).toLong()
                    value = animation.getValueFromNanos(time)
                    velocity = animation.getVelocityVectorFromNanos(time).value
                    animation.isFinishedFromNanos(time)
                }
                if (done) break
            }
            value = target
            velocity = 0f
            running = false
        }
    }

    private companion object {
        /** Um fotograma a 60 Hz. */
        const val MaxFirstStepNs = 16_666_667L
    }
}
