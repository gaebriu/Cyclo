package com.gaebriu.cyclo.ui.main

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gaebriu.cyclo.data.SpokenRoutine
import kotlin.math.PI
import kotlin.math.cos
import kotlin.random.Random

/** Os estados da caixa de descrever uma rotina (8186:574, 422, 814 e 934). É sempre a mesma caixa. */
internal enum class DescribePhase { Closed, Waiting, Hearing, Understanding, Failed }

/**
 * O caminho da caixa de descrever, sem Android nem desenho: percebeu, 1-2-3 e cria; não percebeu, 1-2-3-4;
 * silêncio, 1-4. Cancelar fecha em qualquer estado, nunca passa pelo 4 e nunca deixa uma rotina criada:
 * a rotina só sai daqui no fim da espera ([settle]).
 */
@Stable
internal class DescribeFlow(private val random: Random = Random.Default) {
    var phase by mutableStateOf(DescribePhase.Closed)
        private set

    /** O último estado aberto: é o que a caixa mostra enquanto sai. */
    var shown by mutableStateOf(DescribePhase.Waiting)
        private set
    var transcript by mutableStateOf("")
        private set

    /** Falhou por não haver rede nem a língua no aparelho (tem um texto próprio). */
    var offline by mutableStateOf(false)
        private set

    /** Quanto dura a respiração do estado 3, sorteado de cada vez (ms). */
    var breathMs = MinBreathMs
        private set

    private var answer by mutableStateOf<Answer?>(null)

    private class Answer(val routine: SpokenRoutine?, val offline: Boolean)

    val isOpen: Boolean get() = phase != DescribePhase.Closed

    /** Já se sabe se a frase deu uma rotina: a espera pode acabar. */
    val answered: Boolean get() = answer != null

    /** A app começou a ouvir: a primeira vez, ou "Try again". */
    fun listen() {
        if (phase != DescribePhase.Closed && phase != DescribePhase.Failed) return
        transcript = ""
        answer = null
        go(DescribePhase.Waiting)
    }

    /** O que se percebeu até agora. */
    fun hear(text: String) {
        if (text.isEmpty() || (phase != DescribePhase.Waiting && phase != DescribePhase.Hearing)) return
        transcript = text
        go(DescribePhase.Hearing)
    }

    /** A pessoa acabou de falar. Sem nada dito, não há o que perceber: espera-se pela falha. */
    fun finishSpeaking() {
        if (phase != DescribePhase.Hearing) return
        breathMs = random.nextLong(MinBreathMs, MaxBreathMs + 1)
        go(DescribePhase.Understanding)
    }

    /** O texto final ([text]) e o que se percebeu dele (null = nada). */
    fun understood(text: String, routine: SpokenRoutine?) {
        if (!isOpen || phase == DescribePhase.Failed) return
        hear(text)
        answer = Answer(routine, offline = false)
    }

    /** O ditado acabou sem texto. Se já havia alguma coisa dita, passa pela espera como as outras. */
    fun fail(offline: Boolean) {
        when (phase) {
            DescribePhase.Waiting -> {
                this.offline = offline
                go(DescribePhase.Failed)
            }
            DescribePhase.Hearing, DescribePhase.Understanding -> answer = Answer(null, offline)
            else -> Unit
        }
    }

    /** O fim da espera: devolve a rotina a criar (e fecha), ou falha. */
    fun settle(): SpokenRoutine? {
        val result = answer
        if (phase != DescribePhase.Understanding || result == null) return null
        offline = result.offline
        go(if (result.routine != null) DescribePhase.Closed else DescribePhase.Failed)
        return result.routine
    }

    fun cancel() {
        answer = null
        go(DescribePhase.Closed)
    }

    private fun go(next: DescribePhase) {
        phase = next
        if (next != DescribePhase.Closed) shown = next
    }

    companion object {
        /** A espera do estado 3: dá para ler a frase e para uma respiração inteira. */
        const val MinBreathMs = 1_600L
        const val MaxBreathMs = 2_500L
    }
}

/** A respiração do sol e da luz ao fim de [ms], de 0 (em repouso) a 1 (inspirou), com ciclos de [length]. */
internal fun breathAt(ms: Long, length: Long): Float = (1f - cos(2f * PI.toFloat() * (ms % length) / length)) / 2f
