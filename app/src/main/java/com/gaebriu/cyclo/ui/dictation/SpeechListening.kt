package com.gaebriu.cyclo.ui.dictation

import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.sqrt

/** O volume de um bocado de som PCM de 16 bits, em dBFS (0 = o máximo; o silêncio anda pelos −60). */
internal fun pcmDb(pcm: ByteArray, length: Int): Float {
    var sum = 0.0
    val samples = length / 2
    for (i in 0 until samples) {
        val sample = (pcm[i * 2].toInt() and 0xFF) or (pcm[i * 2 + 1].toInt() shl 8)
        sum += sample.toDouble() * sample
    }
    if (samples == 0 || sum == 0.0) return QuietestDb
    return (20 * log10(sqrt(sum / samples) / 32768)).toFloat().coerceAtLeast(QuietestDb)
}

private const val QuietestDb = -96f

/**
 * Ouve o volume e separa a voz do ruído da sala: o chão ([floor]) desce depressa para o som mais baixo
 * e sobe muito devagar, por isso um quarto com barulho não conta como alguém a falar.
 */
internal class VoiceMeter {
    private var floor = -55f

    /** A força da voz, de 0 a 1 (o que move a luz e as barras). */
    var level = 0f
        private set

    /** Se este bocado de som é voz. */
    var speaking = false
        private set

    fun feed(db: Float, seconds: Float) {
        floor = if (db < floor) db + (floor - db) * exp(-seconds / FloorFallS) else minOf(db, floor + FloorRiseDbPerS * seconds)
        floor = floor.coerceIn(-70f, -30f)
        val over = db - floor
        speaking = over > SpeakingDb
        level = ((over - LevelFromDb) / (LevelToDb - LevelFromDb)).coerceIn(0f, 1f)
    }

    private companion object {
        const val FloorFallS = 0.25f
        const val FloorRiseDbPerS = 1f
        const val SpeakingDb = 10f
        const val LevelFromDb = 6f
        const val LevelToDb = 32f
    }
}

/**
 * Se a pessoa já acabou de falar. Não há botão para acabar, por isso é aqui que uma pausa natural se
 * distingue do fim: só acaba quando a voz se cala por [pauseMs] e o texto também já parou.
 *
 * @param sinceStart há quanto tempo se está a ouvir (ms).
 * @param sinceVoice há quanto tempo se ouviu voz pela última vez; null = ainda nenhuma.
 * @param sinceText há quanto tempo o texto mudou pela última vez; null = ainda nenhum.
 */
internal fun speechEnded(sinceStart: Long, sinceVoice: Long?, sinceText: Long?, pauseMs: Long): Boolean = when {
    sinceStart >= MaxListeningMs -> true
    sinceText == null && sinceVoice == null -> sinceStart >= NothingSaidMs
    // Ouviu-se qualquer coisa mas ainda não há texto: o reconhecedor pode vir atrasado.
    sinceText == null -> sinceVoice!! >= NothingUnderstoodMs
    sinceVoice == null || sinceVoice >= pauseMs -> sinceText >= SettledTextMs
    // Com barulho constante (televisão, rua) a voz nunca se cala: vale o texto parado.
    else -> sinceText >= pauseMs + NoisyExtraMs
}

internal const val MaxListeningMs = 60_000L
private const val NothingSaidMs = 7_000L
private const val NothingUnderstoodMs = 3_500L
private const val SettledTextMs = 900L
private const val NoisyExtraMs = 2_500L

/** O que se percebeu até agora: as partes já fechadas e a que o reconhecedor ainda pode corrigir. */
internal class Transcript {
    private var settled = ""
    private var live = ""
    private var catchingUp = false

    /** O mais que já se percebeu da parte que se está a ouvir. */
    private var longest = ""

    /**
     * O reconhecedor deitou fora o fim de uma frase que já tinha percebido ("às 7:45" de "às 7:45 à segunda e
     * à quarta"): o que sobra é meia frase, e dava uma rotina errada.
     */
    var cutShort = false
        private set

    val text: String get() = listOf(settled, live).filter { it.isNotEmpty() }.joinToString(" ")

    fun hear(partial: String) {
        val words = partial.trim()
        // Outro reconhecedor está a ouvir o mesmo som desde o início da parte: enquanto vai mais atrás,
        // fica o que já se via.
        if (words.isEmpty() || (catchingUp && words.length < live.length)) return
        catchingUp = false
        live = words
        if (words.length > longest.length) longest = words
    }

    /** Fecha a parte que se estava a ouvir com o texto final dela ([final] vazio = o que lá estava). */
    fun settle(final: String) {
        if (final.isNotBlank()) live = final.trim()
        // Só uma palavra a menos é uma correção normal.
        val kept = live.lowercase().split(' ')
        val heard = longest.lowercase().split(' ')
        if (heard.size - kept.size >= 2 && heard.subList(0, kept.size) == kept) cutShort = true
        settled = text
        live = ""
        longest = ""
        catchingUp = false
    }

    /** Vai entrar outro reconhecedor, que ouve outra vez desde a última parte fechada. */
    fun listenAgain() {
        catchingUp = live.isNotEmpty()
    }
}
