package com.gaebriu.cyclo.ui.dictation

import android.view.accessibility.AccessibilityManager
import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner

/** Porque é que um ditado acabou sem texto. Cancelar não é uma falha: não avisa ninguém. */
enum class DictationFailure {
    /** Silêncio, ou não se percebeu nada. */
    NothingHeard,

    /** Sem rede e sem a língua instalada no aparelho. */
    OfflineNotReady,

    /** O microfone foi recusado. */
    MicDenied,

    /** O aparelho não tem reconhecimento de voz. */
    Unavailable,
}

/**
 * Ditado por voz sem a interface do Android: quem mostra o estado é a UI da app.
 *
 * A app grava o som ([MicCapture]) e dá-o ao reconhecedor. Assim é ela que decide quando a pessoa
 * acabou ([speechEnded]: uma pausa não corta), mede a voz a sério ([volume]) e, se um reconhecedor
 * falhar a meio, dá o mesmo som ao seguinte ([SpeechEngines]): primeiro o da Google com rede, depois
 * o do próprio aparelho. Só em último caso o reconhecedor abre ele o microfone.
 *
 * - A permissão do microfone pede-se com o diálogo nativo do Android.
 * - Se a permissão for recusada, o botão de ditado desaparece ([isMicVisible]) até ser ativada
 *   nas definições do sistema (volta sozinho quando a app regressa ao primeiro plano).
 * - O idioma é o do telemóvel (ver [SpeechEngines.language]).
 */
@Stable
class SpeechDictationState internal constructor(
    private val context: Context,
    private val pauseMs: Long,
    private val currentOnResult: () -> (String) -> Unit,
    private val currentOnFailure: () -> (DictationFailure) -> Unit,
) {
    var isListening by mutableStateOf(false)
        private set

    /** A pessoa já acabou de falar; falta o texto final. Só vale enquanto [isListening]. */
    var isFinishing by mutableStateOf(false)
        private set

    /** O que se percebeu até agora; as últimas palavras ainda podem mudar. */
    var transcript by mutableStateOf("")
        private set

    /** O volume da voz agora, de 0 a 1 (a última leitura do microfone; ver [rememberVoiceMotion]). */
    var volume by mutableFloatStateOf(0f)
        private set

    private var permissionGranted by mutableStateOf(hasPermission())
    private var permissionDenied by mutableStateOf(false)
    private val recognitionAvailable =
        SpeechRecognizer.isRecognitionAvailable(context) || SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

    private val handler = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(AudioManager::class.java)
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        .build()

    private var capture: MicCapture? = null
    private var recognizer: SpeechRecognizer? = null
    private var pipe: ParcelFileDescriptor? = null
    private var engines: List<SpeechEngine> = emptyList()
    private var engine = 0

    /** Muda a cada reconhecedor novo: o que chegar de um anterior já não conta. */
    private var turn = 0
    private var words = Transcript()

    /** Onde começa, no som gravado, a parte que ainda não está fechada. */
    private var replayFrom = 0
    private var startedAt = 0L
    private var talkedAt = 0L
    private var textAt = 0L
    private var turnAt = 0L

    /** A última vez que o reconhecedor disse alguma coisa, mesmo sem mudar o texto. */
    private var heardAt = 0L

    /** Este reconhecedor está a ouvir som gravado antes de ele entrar. */
    private var replaying = false
    private var answered = false
    private var retried = false
    private var networkFailed = false
    private var finishingAt = 0L

    @Volatile
    private var voiceAt = 0L

    internal var launchPermissionRequest: () -> Unit = {}

    /** O botão de ditado só aparece se o aparelho tiver reconhecimento de voz e a permissão não tiver sido recusada. */
    val isMicVisible: Boolean
        get() = recognitionAvailable && (permissionGranted || !permissionDenied)

    /** Toque no microfone: pede a permissão (se faltar) e começa a ouvir. */
    fun start() {
        if (isListening) return
        when {
            !recognitionAvailable -> currentOnFailure()(DictationFailure.Unavailable)
            hasPermission() -> beginListening()
            else -> launchPermissionRequest()
        }
    }

    /** X, "voltar ao teclado" ou sair da app: deixa de ouvir sem usar o que foi dito. */
    fun cancel() {
        stopEverything()
    }

    internal fun onPermissionResult(granted: Boolean) {
        permissionGranted = granted
        permissionDenied = !granted
        if (granted) beginListening() else currentOnFailure()(DictationFailure.MicDenied)
    }

    /** Reavalia a permissão (por exemplo, depois de o utilizador a ativar nas definições). */
    internal fun refreshPermission() {
        permissionGranted = hasPermission()
        if (permissionGranted) permissionDenied = false
    }

    private fun beginListening() {
        stopEverything()
        words = Transcript()
        transcript = ""
        volume = 0f
        replayFrom = 0
        voiceAt = 0L
        textAt = 0L
        heardAt = 0L
        networkFailed = false
        engines = SpeechEngines.all(context)
        isListening = true
        // Com o TalkBack, primeiro ele diz que a app está a ouvir: senão, era a voz dele que se ditava.
        val talks = context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
        startedAt = SystemClock.elapsedRealtime()
        talkedAt = startedAt
        if (talks) handler.postDelayed(openMicWhenQuiet, WatchMs) else openMic.run()
    }

    /** O TalkBack diz às vezes mais do que uma coisa seguida: o microfone só abre quando ele se cala. */
    private val openMicWhenQuiet = object : Runnable {
        override fun run() {
            val now = SystemClock.elapsedRealtime()
            val talking = audio?.activePlaybackConfigurations.orEmpty()
                .any { it.audioAttributes.usage == AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY }
            if (talking) talkedAt = now
            val quiet = now - startedAt >= TalkBackLeadMs && now - talkedAt >= TalkBackQuietMs
            if (quiet || now - startedAt >= TalkBackLongestMs) openMic.run() else handler.postDelayed(this, WatchMs)
        }
    }

    private val openMic = Runnable {
        startedAt = SystemClock.elapsedRealtime()
        audio?.requestAudioFocus(focus)
        engine = 0
        // Sem microfone para a app (ou um aparelho que não aceita o som dela), abre-o o reconhecedor.
        capture = if (engines[0].fed) MicCapture.open(context) else null
        if (capture == null) engine = engines.indexOfFirst { !it.fed }
        val meter = VoiceMeter()
        capture?.start { db, seconds ->
            meter.feed(db, seconds)
            if (!isFinishing) volume = meter.level
            if (meter.speaking) voiceAt = SystemClock.elapsedRealtime()
        }
        listenWithEngine()
        handler.post(watch)
    }

    /** Começa um reconhecedor novo com o som desde [replayFrom]. */
    private fun listenWithEngine() {
        closeRecognizer()
        val current = engines[engine]
        val mine = ++turn
        turnAt = SystemClock.elapsedRealtime()
        answered = false
        val speech = runCatching { current.create(context) }.getOrNull() ?: return nextEngine()
        recognizer = speech
        speech.setRecognitionListener(Listener(mine))
        val request = current.request(context, pauseMs)
        val sound = capture
        if (current.fed && sound != null) {
            val (reader, writer) = ParcelFileDescriptor.createPipe()
            pipe = reader
            request.feedFrom(reader)
            sound.copyTo(ParcelFileDescriptor.AutoCloseOutputStream(writer), replayFrom)
        }
        replaying = sound != null && sound.size - replayFrom > MicCapture.BytesPerSecond
        words.listenAgain()
        if (runCatching { speech.startListening(request) }.isFailure) nextEngine()
    }

    /**
     * Este reconhecedor não serve: o mesmo som passa ao seguinte. Sem mais nenhum, falha, mesmo que já
     * haja texto: uma frase cortada a meio ("às 7" de "às 7 e meia") dava uma rotina com a hora errada.
     */
    private fun nextEngine() {
        retried = false
        val next = engine + 1
        val following = engines.getOrNull(next)
        // Um que abre ele o microfone só ouve daqui para a frente: não serve com a frase já dita, e sem
        // rede não ia perceber mais do que os outros.
        if (following == null || (capture != null && !following.fed && (networkFailed || isFinishing || words.text.isNotEmpty()))) {
            return fail(if (networkFailed) DictationFailure.OfflineNotReady else DictationFailure.NothingHeard)
        }
        engine = next
        if (!following.fed) {
            capture?.end()
            capture = null
            startedAt = SystemClock.elapsedRealtime()
        }
        listenWithEngine()
    }

    private inner class Listener(private val mine: Int) : RecognitionListener {
        private val stale get() = mine != turn || !isListening

        private fun hear(results: Bundle?, final: Boolean) {
            if (stale) return
            answered = true
            heardAt = SystemClock.elapsedRealtime()
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            if (final) {
                words.settle(text)
                replayFrom = capture?.size ?: 0
            } else {
                words.hear(text)
            }
            if (words.text != transcript) {
                transcript = words.text
                textAt = SystemClock.elapsedRealtime()
            }
        }

        override fun onPartialResults(partialResults: Bundle?) = hear(partialResults, final = false)
        override fun onSegmentResults(segmentResults: Bundle) = hear(segmentResults, final = true)

        override fun onResults(results: Bundle?) {
            if (stale) return
            hear(results, final = true)
            complete()
        }

        override fun onEndOfSegmentedSession() {
            if (!stale) complete()
        }

        override fun onReadyForSpeech(params: Bundle?) {
            if (!stale) turnAt = SystemClock.elapsedRealtime()
        }

        override fun onBeginningOfSpeech() {
            if (!stale) answered = true
        }

        override fun onRmsChanged(rmsdB: Float) {
            if (!stale && capture == null) volume = voiceLevel(rmsdB)
        }

        override fun onError(error: Int) {
            if (stale) return
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                    // Só uma pausa: a pessoa ainda não acabou, por isso continua-se a ouvir daqui.
                    if (capture != null && !isFinishing) {
                        if (SystemClock.elapsedRealtime() - turnAt < 1_000) return nextEngine()
                        words.settle("")
                        replayFrom = capture?.size ?: 0
                        listenWithEngine()
                    } else {
                        complete()
                    }

                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                    networkFailed = true
                    nextEngine()
                }

                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    permissionGranted = hasPermission()
                    if (permissionGranted) return nextEngine()
                    permissionDenied = true
                    fail(DictationFailure.MicDenied)
                }

                SpeechRecognizer.ERROR_SERVER_DISCONNECTED, SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_CLIENT ->
                    // Logo a seguir a fechar outro reconhecedor, o serviço falha às vezes à primeira.
                    if (retried) {
                        nextEngine()
                    } else {
                        retried = true
                        handler.postDelayed({ if (!stale) listenWithEngine() }, RetryMs)
                    }

                else -> nextEngine()
            }
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    /** Dez vezes por segundo: a pessoa já acabou? O reconhecedor responde? */
    private val watch = object : Runnable {
        override fun run() {
            if (!isListening) return
            val now = SystemClock.elapsedRealtime()
            val voice = voiceAt
            when {
                isFinishing -> if (now - maxOf(finishingAt, turnAt, heardAt) > FinishMs) {
                    // O texto parou bem antes da voz: falta o resto da frase. A ouvir uma gravação não dá para
                    // saber até onde ele chegou: aí só vale o texto final.
                    if (!replaying && transcript.isNotEmpty() && voice - textAt < StaleTextMs) complete() else nextEngine()
                }

                capture == null -> if (now - startedAt > MaxListeningMs) complete()

                speechEnded(now - startedAt, (now - voice).takeIf { voice > 0 }, (now - textAt).takeIf { textAt > 0 }, pauseMs) -> {
                    capture?.end()
                    volume = 0f
                    isFinishing = true
                    finishingAt = now
                }

                // Há voz e o reconhecedor não diz nada (ex.: uma rede que não responde).
                !answered && voice > turnAt && now - turnAt > MuteEngineMs && engines.getOrNull(engine + 1)?.fed == true -> nextEngine()
            }
            handler.postDelayed(this, WatchMs)
        }
    }

    private fun complete() {
        words.settle("")
        val text = words.text
        if (text.isEmpty() || words.cutShort) return fail(DictationFailure.NothingHeard)
        OfflineSpeech.online = engines[engine].let { !it.onDevice && !it.offline }
        stopEverything()
        currentOnResult()(text)
    }

    private fun fail(reason: DictationFailure) {
        if (reason == DictationFailure.OfflineNotReady) OfflineSpeech.missing(context)
        stopEverything()
        currentOnFailure()(reason)
    }

    private fun closeRecognizer() {
        turn++
        recognizer?.destroy()
        recognizer = null
        runCatching { pipe?.close() }
        pipe = null
    }

    internal fun stopEverything() {
        handler.removeCallbacks(watch)
        handler.removeCallbacks(openMicWhenQuiet)
        closeRecognizer()
        capture?.end()
        capture = null
        if (isListening) audio?.abandonAudioFocusRequest(focus)
        retried = false
        volume = 0f
        isFinishing = false
        isListening = false
    }

    private fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private companion object {
        const val WatchMs = 100L
        const val RetryMs = 150L

        /** O mínimo antes de abrir o microfone com o TalkBack: ele demora um pouco a começar a falar. */
        const val TalkBackLeadMs = 1_500L
        const val TalkBackQuietMs = 400L
        const val TalkBackLongestMs = 6_000L

        /** Quanto se espera pelo texto final depois de a pessoa acabar. */
        const val FinishMs = 2_500L

        const val StaleTextMs = 1_500L

        /** Com voz a entrar, quanto se espera por um reconhecedor calado antes de passar ao seguinte. */
        const val MuteEngineMs = 3_500L
    }
}

/**
 * @param pauseMs o silêncio que fecha o ditado. Curto para um nome; mais longo para uma frase inteira,
 *        em que as pausas são naturais.
 * @param onFailure chamado quando acaba sem texto (nunca ao cancelar).
 * @param onResult chamado com o texto reconhecido, quando o utilizador acaba de falar.
 */
@Composable
fun rememberSpeechDictation(
    pauseMs: Long = 1_200L,
    onFailure: (DictationFailure) -> Unit = {},
    onResult: (String) -> Unit,
): SpeechDictationState {
    val context = LocalContext.current
    val latestOnResult by rememberUpdatedState(onResult)
    val latestOnFailure by rememberUpdatedState(onFailure)
    val state = remember(context) { SpeechDictationState(context, pauseMs, { latestOnResult }, { latestOnFailure }) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> state.onPermissionResult(granted) }
    state.launchPermissionRequest = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }

    val lifecycleOwner = remember(context) { context.findLifecycleOwner() }
    DisposableEffect(lifecycleOwner, state) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> state.refreshPermission()
                // Sair da app cancela. ON_PAUSE não serve: um diálogo do Android por cima também o dá.
                Lifecycle.Event.ON_STOP -> state.cancel()
                else -> Unit
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose {
            lifecycleOwner?.lifecycle?.removeObserver(observer)
            state.cancel()
        }
    }
    return state
}

private tailrec fun Context.findLifecycleOwner(): LifecycleOwner? = when (this) {
    is LifecycleOwner -> this
    is ContextWrapper -> baseContext.findLifecycleOwner()
    else -> null
}
