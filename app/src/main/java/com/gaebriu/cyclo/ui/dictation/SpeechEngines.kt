package com.gaebriu.cyclo.ui.dictation

import android.app.LocaleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.Settings
import android.speech.ModelDownloadListener
import android.speech.RecognitionService
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.gaebriu.cyclo.ui.i18n.appLocale
import java.util.Locale

/**
 * Uma maneira de passar a voz a texto: que reconhecedor, em que língua e com que som.
 *
 * @property service o serviço a usar; null = o que o telemóvel tem escolhido.
 * @property onDevice o reconhecedor do próprio aparelho, que nunca usa a rede.
 * @property offline pede ao serviço que não use a rede (sem garantias, segundo o Android).
 * @property fed se lhe damos o som da app; senão é ele que abre o microfone.
 */
internal class SpeechEngine(
    val language: String,
    val service: ComponentName? = null,
    val onDevice: Boolean = false,
    val offline: Boolean = false,
    val fed: Boolean = true,
) {
    fun create(context: Context): SpeechRecognizer = when {
        onDevice -> SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        service != null -> SpeechRecognizer.createSpeechRecognizer(context, service)
        else -> SpeechRecognizer.createSpeechRecognizer(context)
    }

    fun request(context: Context, pauseMs: Long): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        if (offline) putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        if (!fed) {
            // Aqui é o serviço que decide quando a pessoa acabou; pode ignorar estes tempos.
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, pauseMs.toInt())
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, pauseMs.toInt())
        }
    }
}

/** O som vem de [reader], e a sessão só acaba quando ele se fecha: as pausas não a cortam. */
internal fun Intent.feedFrom(reader: ParcelFileDescriptor) {
    putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, reader)
    putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, MicCapture.SampleRate)
    putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
    putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, MicCapture.Encoding)
    putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE)
}

internal object SpeechEngines {
    /**
     * Por ordem de tentativa: o da Google com rede (costuma acertar mais), o do aparelho, os da Google
     * sem rede e, no fim, o do telemóvel a abrir ele o microfone. Um que não sirva responde logo com um
     * erro, por isso não é preciso perguntar antes quais têm a língua instalada.
     */
    fun all(context: Context): List<SpeechEngine> {
        val language = language(context)
        val google = googleServices(context)
        val languages = offlineLanguages(language)
        return buildList {
            // Sem nenhum serviço da Google, o do telemóvel vem primeiro: não se sabe se aceita o som da app.
            add(google.firstOrNull()?.let { SpeechEngine(language, it) } ?: SpeechEngine(language, fed = false))
            if (SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) languages.forEach { add(SpeechEngine(it, onDevice = true)) }
            google.forEach { service -> languages.forEach { add(SpeechEngine(it, service, offline = true)) } }
            if (google.isNotEmpty()) add(SpeechEngine(language, fed = false))
        }
    }

    /** Os serviços da Google que o telemóvel tem, primeiro o escolhido nas definições dele. */
    private fun googleServices(context: Context): List<ComponentName> {
        val chosen = Settings.Secure.getString(context.contentResolver, "voice_recognition_service")?.let(ComponentName::unflattenFromString)
        return context.packageManager.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0)
            .map { ComponentName(it.serviceInfo.packageName, it.serviceInfo.name) }
            .filter { it.packageName in GooglePackages }
            .sortedBy { if (it == chosen) -1 else GooglePackages.indexOf(it.packageName) }
    }

    /** A língua do telemóvel; se não for português nem inglês, a da app. */
    private fun language(context: Context): String {
        val phone = context.getSystemService(LocaleManager::class.java)?.systemLocales?.takeIf { !it.isEmpty }?.get(0)
        return speechLanguage(phone ?: Locale.getDefault(), context.appLocale())
    }

    private val GooglePackages = listOf("com.google.android.googlequicksearchbox", "com.google.android.tts")
}

internal fun speechLanguage(phone: Locale, app: Locale): String {
    val locale = listOf(phone, app).firstOrNull { it.language == "pt" || it.language == "en" } ?: Locale.US
    return when {
        locale.language == "pt" -> if (locale.country == "BR") "pt-BR" else "pt-PT"
        locale.country.length == 2 -> "en-${locale.country}"
        else -> "en-US"
    }
}

/**
 * As línguas a experimentar no aparelho. O português de Portugal não existe offline nos reconhecedores
 * da Google (28/12/2026): o do Brasil percebe a hora, os dias e o motivo ditos por um português.
 */
internal fun offlineLanguages(language: String): List<String> =
    listOf(language, if (language.startsWith("pt")) "pt-BR" else "en-US").distinct()

/**
 * A língua instalada no aparelho, para o ditado funcionar sem rede. O Android pede autorização para a
 * descarregar: pede-se depois da primeira rotina criada por voz e, se a pessoa recusar, só outra vez
 * depois de lhe ter feito falta (decisão do utilizador, Cyclo 3.4.4).
 */
internal object OfflineSpeech {
    /** O último ditado que deu texto usou a rede. */
    var online = false

    private fun prefs(context: Context) = context.getSharedPreferences("dictation", Context.MODE_PRIVATE)

    /** Tentou-se sem rede e não havia língua instalada. */
    fun missing(context: Context) {
        online = false
        prefs(context).edit().putBoolean("missing", true).apply()
    }

    /** Depois de uma rotina criada por voz: instala a língua, se ainda faltar e for altura de pedir. */
    fun prepare(context: Context) {
        val prefs = prefs(context)
        if (!online || (prefs.getBoolean("asked", false) && !prefs.getBoolean("missing", false))) return
        val engine = SpeechEngines.all(context).firstOrNull { it.onDevice || it.offline } ?: return
        val recognizer = runCatching { engine.create(context) }.getOrNull() ?: return
        val request = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        val languages = offlineLanguages(engine.language)
        recognizer.checkRecognitionSupport(
            request,
            context.mainExecutor,
            object : RecognitionSupportCallback {
                override fun onSupportResult(support: RecognitionSupport) {
                    val ready = support.installedOnDeviceLanguages + support.pendingOnDeviceLanguages
                    val missing = languages.firstOrNull { it in support.supportedOnDeviceLanguages }
                    if (languages.any { it in ready } || missing == null) {
                        recognizer.destroy()
                        return
                    }
                    prefs.edit().putBoolean("asked", true).putBoolean("missing", false).apply()
                    request.putExtra(RecognizerIntent.EXTRA_LANGUAGE, missing)
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return recognizer.triggerModelDownload(request)
                    recognizer.triggerModelDownload(
                        request,
                        context.mainExecutor,
                        object : ModelDownloadListener {
                            override fun onProgress(completedPercent: Int) = Unit
                            override fun onSuccess() = recognizer.destroy()
                            override fun onScheduled() = recognizer.destroy()
                            override fun onError(error: Int) = recognizer.destroy()
                        },
                    )
                }

                // Não se fecha aqui: alguns serviços dão um erro antes da resposta boa.
                override fun onError(error: Int) = Unit
            },
        )
    }
}
