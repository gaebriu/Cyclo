package com.gaebriu.cyclo.ui.dictation

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import com.gaebriu.cyclo.BuildConfig
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlin.concurrent.thread

/**
 * O microfone da app durante um ditado. O som fica só em memória e serve para três coisas: chega ao
 * reconhecedor ([copyTo]), mede a voz ([onSound]) e, se o reconhecedor falhar a meio (a rede caiu),
 * volta a ser dado a outro desde o ponto certo, sem a pessoa ter de repetir.
 */
internal class MicCapture private constructor(private val read: (ByteArray) -> Int, private val release: () -> Unit) {
    private val lock = Object()
    private var data = ByteArray(BytesPerSecond * 8)
    private var ended = false

    /** Quantos bytes já se gravaram. */
    var size = 0
        private set

    /** Começa a gravar noutra thread. [onSound] recebe cada bocado (dBFS, segundos) nessa thread. */
    fun start(onSound: (db: Float, seconds: Float) -> Unit) = thread(name = "cyclo-mic", isDaemon = true) {
        val chunk = ByteArray(ChunkBytes)
        while (!ended && size < BytesPerSecond * (MaxListeningMs / 1000).toInt()) {
            val count = read(chunk)
            if (count <= 0) break
            synchronized(lock) {
                if (size + count > data.size) data = data.copyOf(data.size * 2)
                chunk.copyInto(data, size, 0, count)
                size += count
                lock.notifyAll()
            }
            onSound(pcmDb(chunk, count), count.toFloat() / BytesPerSecond)
        }
        end()
        release()
    }

    /** Deixa de gravar. Quem está a copiar o som ainda o entrega todo. */
    fun end() = synchronized(lock) {
        ended = true
        lock.notifyAll()
    }

    /** Dá o som desde [from] a [out], ao vivo, até o microfone parar; fecha [out] no fim. */
    fun copyTo(out: OutputStream, from: Int) = thread(name = "cyclo-mic-out", isDaemon = true) {
        var position = from
        // O reconhecedor pode fechar o lado dele a qualquer momento: não é um erro nosso.
        runCatching {
            out.use {
                while (true) {
                    val part = synchronized(lock) {
                        while (position >= size && !ended) lock.wait()
                        data.copyOfRange(position, minOf(size, position + BytesPerSecond / 4))
                    }
                    if (part.isEmpty()) break
                    it.write(part)
                    position += part.size
                }
            }
        }
    }

    companion object {
        const val SampleRate = 16_000
        const val Encoding = AudioFormat.ENCODING_PCM_16BIT
        const val BytesPerSecond = SampleRate * 2

        /** 20 ms: a luz responde logo ao começo da fala. */
        private const val ChunkBytes = BytesPerSecond / 50

        /** O microfone, ou null se não abrir (ex.: ocupado por uma chamada). Precisa da permissão já dada. */
        @SuppressLint("MissingPermission")
        fun open(context: Context): MicCapture? {
            if (BuildConfig.DEBUG) fakeMic(context)?.let { return it }
            val minimum = AudioRecord.getMinBufferSize(SampleRate, AudioFormat.CHANNEL_IN_MONO, Encoding)
            if (minimum <= 0) return null
            val record = runCatching {
                AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SampleRate, AudioFormat.CHANNEL_IN_MONO, Encoding, maxOf(minimum, BytesPerSecond / 2))
            }.getOrNull() ?: return null
            if (record.state != AudioRecord.STATE_INITIALIZED || runCatching { record.startRecording() }.isFailure) {
                record.release()
                return null
            }
            return MicCapture({ record.read(it, 0, it.size) }) {
                runCatching { record.stop() }
                record.release()
            }
        }

        /**
         * Só na versão de desenvolvimento: com um mic.wav (16 kHz, mono, 16 bits) na pasta de ficheiros
         * externos da app, é ele que "fala", ao ritmo certo e seguido de silêncio. O emulador não tem voz.
         */
        private fun fakeMic(context: Context): MicCapture? {
            val file = File(context.getExternalFilesDir(null), "mic.wav").takeIf { it.exists() } ?: return null
            val input: InputStream = file.inputStream().buffered().apply { skip(44) }
            val start = SystemClock.elapsedRealtime()
            var sent = 0L
            return MicCapture(
                read = { chunk ->
                    val count = input.read(chunk).coerceAtLeast(0)
                    chunk.fill(0, count)
                    sent += chunk.size
                    SystemClock.sleep((start + sent * 1000 / BytesPerSecond - SystemClock.elapsedRealtime()).coerceAtLeast(0))
                    chunk.size
                },
                release = input::close,
            )
        }
    }
}
