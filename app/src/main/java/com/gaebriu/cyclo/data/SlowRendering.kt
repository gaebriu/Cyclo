package com.gaebriu.cyclo.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Decide se a app está a desenhar devagar (cyclo-running-slow, Cyclo 3.4.1) a partir dos tempos de cada
 * fotograma que o Android dá ([frame]; ver ui/effects/RenderingPerformance.kt). Contas puras, sem relógio.
 *
 * - Fotograma lento: falhou o prazo que o Android lhe deu (é o que se vê como um salto) E demorou mais
 *   de [SlowFrameNs]: num ecrã de 120 Hz, falhar um prazo de 8 ms não é a app estar lenta.
 * - Amostra: [SampleFrames] fotogramas; é lenta com [SlowPercent] % ou mais de fotogramas lentos.
 * - Lentidão a sério: [SlowSamples] amostras lentas nas últimas [RecentSamples], com pelo menos
 *   [SampleEveryNs] entre o início de cada uma. Um soluço cabe numa só amostra.
 * - Ao fim de [MaxSamples] amostras sem lentidão, está bem: não se mede mais até a app voltar a abrir.
 * - Os primeiros [WarmUpNs] depois de cada [begin] (o arranque, voltar à app, a passagem das texturas)
 *   e o primeiro fotograma depois de o ecrã estar parado não contam.
 */
class SlowRendering {
    private val _verdict = MutableStateFlow<Boolean?>(null)

    /** null = ainda a medir; true = lenta; false = está bem. Com um veredicto, deixa de se medir. */
    val verdict: StateFlow<Boolean?> = _verdict.asStateFlow()

    private val samples = ArrayDeque<Boolean>()
    private var sampleCount = 0
    private var frames = 0
    private var slowFrames = 0
    private var warmUntil = Unset
    private var nextSampleAt = Unset
    private var lastEnd = Unset

    /** A medição (re)começa: as amostras já feitas ficam; a que ia a meio, não. */
    @Synchronized
    fun begin() {
        frames = 0
        slowFrames = 0
        warmUntil = Unset
        lastEnd = Unset
    }

    /** Esquece tudo (as texturas desligaram-se ou ficaram em pausa). */
    @Synchronized
    fun reset() {
        begin()
        samples.clear()
        sampleCount = 0
        nextSampleAt = Unset
        _verdict.value = null
    }

    /** Um fotograma: quando devia ter começado, quanto demorou (com a GPU) e o prazo dele, em ns. */
    @Synchronized
    fun frame(startNs: Long, totalNs: Long, deadlineNs: Long) {
        if (_verdict.value != null) return
        if (warmUntil == Unset) warmUntil = startNs + WarmUpNs
        val wasIdle = lastEnd == Unset || startNs - lastEnd > IdleNs
        lastEnd = startNs + totalNs
        if (wasIdle || startNs < warmUntil) return
        if (frames == 0) {
            if (nextSampleAt != Unset && startNs < nextSampleAt) return
            nextSampleAt = startNs + SampleEveryNs
        }
        frames++
        if (totalNs > deadlineNs && totalNs > SlowFrameNs) slowFrames++
        if (frames < SampleFrames) return

        samples.addLast(slowFrames * 100 >= SampleFrames * SlowPercent)
        if (samples.size > RecentSamples) samples.removeFirst()
        sampleCount++
        frames = 0
        slowFrames = 0
        when {
            samples.count { it } >= SlowSamples -> _verdict.value = true
            sampleCount >= MaxSamples -> _verdict.value = false
        }
    }

    private companion object {
        const val SlowFrameNs = 25_000_000L
        const val SampleFrames = 60
        const val SlowPercent = 30
        const val SlowSamples = 3
        const val RecentSamples = 5
        const val MaxSamples = 10
        const val SampleEveryNs = 10_000_000_000L
        const val WarmUpNs = 8_000_000_000L

        /** Sem desenhar durante isto, o ecrã esteve parado (o processador abrandou). */
        const val IdleNs = 100_000_000L
        const val Unset = Long.MIN_VALUE
    }
}
