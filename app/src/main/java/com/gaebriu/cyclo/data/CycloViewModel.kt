package com.gaebriu.cyclo.data

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.provider.DocumentsContract
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gaebriu.cyclo.R
import com.gaebriu.cyclo.reminder.LogSleepReminder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate

/**
 * Mensagem da barra de baixo (undo-action): um texto e, opcionalmente, um botão à direita
 * ("Undo" depois de apagar, "Try again" depois de um erro).
 */
@Immutable
class AppMessage(
    val id: Long,
    val text: String,
    val actionLabel: String? = null,
    val action: (() -> Unit)? = null,
    val isError: Boolean = false,
    /** Repetida com a mesma já à vista, a barra abana em vez de entrar outra vez (Cyclo 3.4.2). */
    val shakes: Boolean = false,
)

/** Os dados da app e tudo o que os muda. As escritas que falham mostram o erro com "Try again". */
class CycloViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = CycloRepository(application)

    /** null enquanto ainda não se leu nada (o ecrã de abertura espera por isto). */
    val data: StateFlow<CycloData?> = repository.data
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _message = MutableStateFlow<AppMessage?>(null)
    val message: StateFlow<AppMessage?> = _message.asStateFlow()
    private var nextMessageId = 0L

    private fun string(id: Int) = getApplication<Application>().getString(id)

    /** Devolve o id, para quem a quiser tirar antes do tempo ([dismissMessage]). */
    fun showMessage(text: String, actionLabel: String? = null, isError: Boolean = false, shakes: Boolean = false, action: (() -> Unit)? = null): Long {
        _message.value = AppMessage(++nextMessageId, text, actionLabel, action, isError, shakes)
        return nextMessageId
    }

    fun dismissMessage(id: Long) {
        if (_message.value?.id == id) _message.value = null
    }

    /** Corre uma escrita; se falhar, mostra o erro com um botão para tentar outra vez. */
    private fun write(onSuccess: () -> Unit = {}, onFailure: () -> Unit = {}, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onFailure()
                showMessage(
                    text = string(R.string.error_save_failed),
                    actionLabel = string(R.string.try_again),
                    isError = true,
                ) { write(onSuccess, onFailure, block) }
            }
        }
    }

    /** [onboarding]: a rotina do tutorial, com os lembretes do Introduction 6 (null = uma rotina nova). */
    fun addRoutine(draft: RoutineDraft, onboarding: OnboardingReminders?, onSaved: () -> Unit, onFailed: () -> Unit) =
        write(onSaved, onFailed) { repository.addRoutine(draft, onboarding, System.currentTimeMillis()) }

    /**
     * Guarda uma rotina descrita por voz (Cyclo 3.4.4) e mostra "Routine created" com "Undo".
     *
     * @param onUndo recebe o id da rotina nova: quem mostra a lista é que a tira, com a animação dela.
     */
    fun addSpokenRoutine(draft: RoutineDraft, anchorMillis: Long, onSaved: (Long) -> Unit, onUndo: (Long) -> Unit) {
        var id = 0L
        write(
            onSuccess = {
                onSaved(id)
                showMessage(string(R.string.routine_created), string(R.string.undo)) { onUndo(id) }
            },
        ) { id = repository.addRoutine(draft, null, anchorMillis) }
    }

    /** Apaga sem mensagem (o "Undo" de "Routine created"). */
    fun removeRoutine(id: Long) = write { repository.deleteRoutine(id) }

    fun updateRoutine(id: Long, draft: RoutineDraft, onSaved: () -> Unit, onFailed: () -> Unit) =
        write(onSaved, onFailed) { repository.updateRoutine(id, draft, System.currentTimeMillis()) }

    fun setRoutineActive(id: Long, active: Boolean) =
        write { repository.setRoutineActive(id, active, System.currentTimeMillis()) }

    /** Apaga logo e mostra "Routine removed" com "Undo", que a volta a pôr no mesmo sítio. */
    fun deleteRoutine(routine: Routine) {
        val index = data.value?.routines?.indexOfFirst { it.id == routine.id } ?: 0
        write(
            onSuccess = {
                showMessage(string(R.string.routine_removed), string(R.string.undo)) {
                    write { repository.restoreRoutine(routine, index) }
                }
            },
        ) { repository.deleteRoutine(routine.id) }
    }

    /**
     * "Archive" do more-b (Cyclo 3.2.9): sai da lista para o arquivo e mostra "Routine archived" com
     * "Undo", que a volta a pôr no mesmo sítio.
     */
    fun archiveRoutine(routine: Routine) {
        val index = data.value?.routines?.indexOfFirst { it.id == routine.id } ?: 0
        write(
            onSuccess = {
                showMessage(string(R.string.routine_archived), string(R.string.undo)) {
                    write { repository.unarchiveRoutine(routine, index) }
                }
            },
        ) { repository.archiveRoutine(routine.id) }
    }

    /** "Add back" do arquivo: volta para o fim da lista, com "Routine back in your list" (sem botão). */
    fun restoreArchived(routine: Routine, onDone: () -> Unit) =
        write(onSuccess = {
            onDone()
            showMessage(string(R.string.routine_restored))
        }) { repository.restoreArchived(routine.id) }

    /** Apagar uma arquivada: de vez, com "Routine removed" e "Undo" (volta ao mesmo lugar do arquivo). */
    fun deleteArchived(routine: Routine) {
        val index = data.value?.archived?.indexOfFirst { it.id == routine.id } ?: 0
        write(
            onSuccess = {
                showMessage(string(R.string.routine_removed), string(R.string.undo)) {
                    write { repository.restoreDeletedArchived(routine, index) }
                }
            },
        ) { repository.deleteArchived(routine.id) }
    }

    /** O que aconteceu ao enviar uma rotina para a app de relógio ([com.gaebriu.cyclo.reminder.ClockApp]). */
    fun clockResult(result: com.gaebriu.cyclo.reminder.ClockApp.Result, retry: () -> Unit) {
        when (result) {
            com.gaebriu.cyclo.reminder.ClockApp.Result.Sent -> showMessage(string(R.string.clock_sent))
            com.gaebriu.cyclo.reminder.ClockApp.Result.Missing -> showMessage(string(R.string.clock_missing), isError = true)
            com.gaebriu.cyclo.reminder.ClockApp.Result.Failed ->
                showMessage(string(R.string.clock_failed), string(R.string.try_again), isError = true, action = retry)
        }
    }

    /**
     * "+" junta um café
 com a hora de agora (o [BedtimeEngine] usa-a para saber quanto ainda atua à
     * hora de deitar); "−" tira o mais recente.
     */
    fun changeCaffeine(delta: Int) {
        val now = System.currentTimeMillis()
        write {
            repository.updateDailyLog(logDay()) {
                val count = (it.caffeine + delta).coerceIn(0, MaxCaffeine)
                val times = when {
                    count > it.caffeine -> it.caffeineTimes + List(count - it.caffeine) { now }
                    count < it.caffeine -> it.caffeineTimes.dropLast(it.caffeine - count)
                    else -> it.caffeineTimes
                }
                it.copy(caffeine = count, caffeineTimes = times.takeLast(count))
            }
        }
    }

    /**
     * O "+" e o "−" da água (water-meter-group, beta-3.0): [steps] passos de [Hydration.StepMl], entre
     * 0 e [Hydration.MaxMl]. Sem botão de repor (como a cafeína, desde a beta-3.0): o "−" volta atrás.
     */
    fun changeWater(steps: Int) {
        // Cyclo 3.1: a hora de cada copo (o lembrete da água vê quando foi o último); "−" tira o mais recente.
        val now = System.currentTimeMillis()
        write {
            repository.updateDailyLog(logDay()) {
                val water = (it.water + steps * Hydration.StepMl).coerceIn(0, Hydration.MaxMl)
                val glasses = water / Hydration.StepMl
                val before = it.water / Hydration.StepMl
                val times = when {
                    glasses > before -> it.waterTimes + List(glasses - before) { now }
                    glasses < before -> it.waterTimes.dropLast(before - glasses)
                    else -> it.waterTimes
                }
                it.copy(water = water, waterTimes = times.takeLast(glasses))
            }
        }
    }

    /** Marcar um fator guarda também a hora (ver [BedtimeEngine]); desmarcar apaga-a. */
    fun toggleFactor(factor: SleepFactor) {
        val now = System.currentTimeMillis()
        write {
            repository.updateDailyLog(logDay()) {
                if (factor in it.factors) {
                    it.copy(factors = it.factors - factor, factorTimes = it.factorTimes - factor)
                } else {
                    it.copy(factors = it.factors + factor, factorTimes = it.factorTimes + (factor to now))
                }
            }
        }
    }

    fun setMood(mood: Float) = write {
        repository.updateDailyLog(logDay()) { it.copy(mood = mood.coerceIn(0f, 1f)) }
    }

    /**
     * O dia do registo de agora ([cycloDay], beta-3.0): da meia-noite até à hora de acordar ainda é
     * o dia anterior, por isso o que se marca de madrugada conta para essa noite.
     */
    private fun logDay(): LocalDate = cycloDay(data.value?.routines.orEmpty(), java.time.LocalDateTime.now())

    // --- Tracking ---------------------------------------------------------------------------

    /**
     * A app está à vista: o dia da Cyclo de agora ([cycloDay], que começa à hora de acordar, ver
     * [countsAsOpened]) fica marcado como "aberto" (a cafeína e o humor dele contam na Tracking).
     * Da meia-noite até acordar, conta para o dia anterior. Só escreve uma vez por dia.
     * Chamado pela atividade (ao voltar à frente e a cada minuto à vista), nunca por widgets ou alarmes.
     */
    fun markOpened() {
        val current = data.value ?: return
        // Com a app à vista à meia-noite, a mudança do dia não espera pelo alarme.
        val day = LocalDate.now()
        if (current.removeOneTime && sweptDay != day) {
            sweptDay = day
            viewModelScope.launch { runCatching { repository.sweepOneTime() } }
        }
        if (!current.onboarded) return
        // O dia da Cyclo de agora já começou sempre (começa à hora de acordar): abrir conta para ele.
        val today = cycloDay(current.routines, java.time.LocalDateTime.now())
        // Só não escreve se o registo GUARDADO já for o de hoje e estiver aberto: um registo noutro
        // dia (ex.: à frente, depois de as rotinas mudarem) passa pelo updateDailyLog, que o arruma e guarda.
        if (current.dailyLog?.let { it.date == today && it.opened } == true) return
        write { repository.updateDailyLog(today) { if (it.opened) it else it.copy(opened = true) } }
    }

    /**
     * "Done" do action-menu-log-sleep: o sono de hoje fica registado (uma vez por dia). A notificação
     * "How well did you sleep last night?", se ainda estiver à vista, sai (já não faz falta).
     */
    fun logSleep(quality: SleepQuality) = write(onSuccess = { LogSleepReminder.cancelNotification(getApplication()) }) {
        repository.updateDailyLog(logDay()) { if (it.sleep != null) it else it.copy(sleep = quality, opened = true) }
    }

    /**
     * Pedido para abrir a Tracking com o action-menu-log-sleep (o toque na notificação do lembrete
     * "Log sleep"). A [com.gaebriu.cyclo.ui.CycloApp] consome-o quando o ecrã principal está pronto.
     */
    private val _logSleepRequest = MutableStateFlow(false)
    val logSleepRequest: StateFlow<Boolean> = _logSleepRequest.asStateFlow()

    fun requestLogSleep() {
        _logSleepRequest.value = true
    }

    fun consumeLogSleepRequest() {
        _logSleepRequest.value = false
    }

    // --- Prompts (Cyclo 3.2.3, ver data/Prompts.kt) ----------------------------------------------

    private val prompts = PromptStore(application)

    /** O que ficou guardado dos X dos prompts. */
    val promptMemory: StateFlow<PromptMemory> = prompts.memory

    /**
     * O X de um prompt (as regras de cada um estão em [PromptRules]). Cyclo 3.2.9: diz quando volta,
     * com "Undo", que o mostra outra vez logo.
     */
    fun dismissPrompt(prompt: CycloPrompt) {
        if (prompt == CycloPrompt.NewUpdate) return
        val before = prompts.memory.value
        prompts.dismiss(prompt, logDay(), System.currentTimeMillis(), com.gaebriu.cyclo.BuildConfig.VERSION_CODE)
        val text = when (prompt) {
            CycloPrompt.SleepEvaluation -> R.string.prompt_dismissed_tomorrow
            CycloPrompt.KeepProgressSafe, CycloPrompt.RunningSlow -> R.string.prompt_dismissed_update
            else -> R.string.prompt_dismissed_week
        }
        showMessage(string(text), actionLabel = string(R.string.undo)) { prompts.undoDismiss(prompt, before) }
    }


    private val _updateDismissedTag = MutableStateFlow<String?>(null)

    /**
     * A tag da versão nova cujo new-update-group se fechou (Cyclo 3.2.3): só volta quando a app voltar
     * a abrir. Vive no ViewModel: sobrevive a rodar o ecrã, mas não a fechar a app (acaba com a
     * atividade). Até à 3.2.2 ficava 12 horas guardado.
     */
    val updateDismissedTag: StateFlow<String?> = _updateDismissedTag.asStateFlow()

    /** O X do new-update-group: "We'll remind you later" com "Undo", que o volta a mostrar logo. */
    fun dismissUpdate(tag: String) {
        _updateDismissedTag.value = tag
        showMessage(string(R.string.update_dismissed), actionLabel = string(R.string.undo)) {
            if (_updateDismissedTag.value == tag) _updateDismissedTag.value = null
        }
    }

    fun setUse24Hour(use24Hour: Boolean) = write { repository.setUse24Hour(use24Hour) }

    /** "Advanced textures" (definições, Performance). */
    fun setAdvancedTextures(on: Boolean) = write { repository.setAdvancedTextures(on) }

    /** "Pause in battery saver" (Appearance, Cyclo 3.4.1). */
    fun setPauseInBatterySaver(on: Boolean) = write { repository.setPauseInBatterySaver(on) }
    fun setReduceMotion(on: Boolean) = write { repository.setReduceMotion(on) }

    /** O que se mediu do desenho nesta abertura da app (o cyclo-running-slow). */
    val slowRendering = SlowRendering()

    /** O último dia em que se viram as "Only once" que já passaram (ver [markOpened]). */
    private var sweptDay: LocalDate? = null

    /** Settings → Routines (Cyclo 3.4.2). */
    fun setCardButtons(buttons: List<CardAction>) = write { repository.setCardButtons(buttons) }
    fun setRemoveOneTime(on: Boolean) = write { repository.setRemoveOneTime(on) }

    /** "Hydration" (Settings → Reminders, Cyclo 3.1). */
    fun setHydrationReminder(on: Boolean) = write { repository.setHydrationReminder(on) }

    /** "Automatic backups" (Settings → Data, Cyclo 3.1). */
    fun setAutoBackup(on: Boolean) = write { repository.setAutoBackup(on) }

    /** Nova ordem das rotinas (arrastar nas rotinas guardadas). */
    fun reorderRoutines(ids: List<Long>) = write { repository.reorderRoutines(ids) }

    /** Nova ordem dos blocos do Feed (arrastar no Feed). */
    fun setFeedOrder(order: List<FeedSection>) = write { repository.setFeedOrder(order) }

    /**
     * Guarda o versionCode desta abertura (o "acabou de ser atualizada" só vale uma vez). Numa
     * atualização (já havia outra versão guardada), faz antes a cópia automática, se estiver ligada.
     */
    fun markVersionSeen(versionCode: Int) {
        val current = data.value
        val previous = current?.lastRunVersion
        if (current != null && current.onboarded && previous != null && previous != versionCode) {
            AutoBackup.appUpdated(getApplication(), current)
        }
        write { repository.setLastRunVersion(versionCode) }
    }

    fun setAge(age: Int) {
        if (age in AgeRange) write { repository.setAge(age) }
    }

    fun setChronotype(chronotype: Chronotype) = write { repository.setChronotype(chronotype) }

    fun setFallAsleep(time: FallAsleepTime) = write { repository.setFallAsleep(time) }

    /** O interruptor "Bedtime". Ligar só chega aqui com a autorização de notificações dada. */
    fun setBedtimeReminder(on: Boolean) = write { repository.setBedtimeReminder(on) }

    /** O interruptor "Log sleep" (Beta 2.3). Como o "Bedtime": ligar só chega aqui com autorização. */
    fun setLogSleepReminder(on: Boolean) = write { repository.setLogSleepReminder(on) }

    /** Autorização de notificações recusada: o interruptor fica desligado. */
    fun notificationsDenied() = showMessage(string(R.string.settings_notifications_denied))

    /** Rotina a abrir no editor, pedida pelo lápis do widget (a [com.gaebriu.cyclo.ui.CycloApp] consome-a). */
    private val _editRequest = MutableStateFlow<Long?>(null)
    val editRequest: StateFlow<Long?> = _editRequest.asStateFlow()

    fun requestEdit(routineId: Long) {
        _editRequest.value = routineId
    }

    fun consumeEditRequest() {
        _editRequest.value = null
    }

    /** O lançador não deixa fixar o widget a partir da app. */
    fun widgetPinUnsupported() = showMessage(string(R.string.widget_pin_unsupported))

    /** "Describe a routine" sem microfone, ou num telemóvel sem reconhecimento de voz. */
    fun cannotListen(micDenied: Boolean) = showMessage(string(if (micDenied) R.string.describe_mic_denied else R.string.describe_unavailable))

    /** Não há nada para abrir a página do GitHub. */
    fun gitHubOpenFailed() = showMessage(string(R.string.github_open_failed), isError = true)

    // --- Exportar e repor -------------------------------------------------------------------

    /** Pedidos para abrir o seletor de ficheiros do sistema (o "Try again" das mensagens). */
    private val _pickerRequests = MutableSharedFlow<FilePicker>(extraBufferCapacity = 1)
    val pickerRequests: SharedFlow<FilePicker> = _pickerRequests.asSharedFlow()

    /** Uma cópia lida e válida, à espera da confirmação (action-menu-big). */
    private val _pendingRestore = MutableStateFlow<BackupContents?>(null)
    val pendingRestore: StateFlow<BackupContents?> = _pendingRestore.asStateFlow()

    /** A reposição está a decorrer (loading-data). */
    private val _restoring = MutableStateFlow(false)
    val restoring: StateFlow<Boolean> = _restoring.asStateFlow()

    private fun retry(picker: FilePicker): () -> Unit = { _pickerRequests.tryEmit(picker) }

    /** Nome sugerido para a cópia: cyclo-backup-AAAA-MM-DD.json. */
    fun backupFileName(): String = "cyclo-backup-${LocalDate.now()}.json"

    /**
     * Escreve a cópia no ficheiro escolhido no seletor ([uri] null = o utilizador voltou atrás: não se
     * mostra nada). Só diz que correu bem depois de o ficheiro estar escrito e fechado.
     */
    fun exportTo(uri: Uri?) {
        if (uri == null) return
        val app = getApplication<Application>()
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val current = repository.data.first()
                    val json = buildBackupJson(current, Instant.now(), appVersionName(app))
                    // "wt": apaga o que lá estivesse (com "w" alguns fornecedores não cortam o ficheiro).
                    val stream = app.contentResolver.openOutputStream(uri, "wt") ?: return@withContext false
                    stream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Não deixa um ficheiro vazio ou a meio para trás.
                    runCatching { DocumentsContract.deleteDocument(app.contentResolver, uri) }
                    false
                }
            }
            if (ok) {
                showMessage(string(R.string.export_done))
            } else {
                showMessage(string(R.string.export_failed), string(R.string.try_again), isError = true, action = retry(FilePicker.Export))
            }
        }
    }

    /**
     * Lê e valida a cópia escolhida ([uri] null = o utilizador voltou atrás: não se mostra nada). Se
     * for válida, fica à espera da confirmação ([pendingRestore]); nada muda nos dados até lá.
     */
    fun readBackup(uri: Uri?) {
        if (uri == null) return
        val app = getApplication<Application>()
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) {
                try {
                    app.contentResolver.openInputStream(uri)?.use { input ->
                        val bytes = input.readNBytes(MaxBackupBytes + 1)
                        if (bytes.size > MaxBackupBytes) null else String(bytes, Charsets.UTF_8)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
            }
            if (text == null) {
                showMessage(string(R.string.restore_unreadable), string(R.string.try_again), isError = true, action = retry(FilePicker.Restore))
                return@launch
            }
            when (val result = withContext(Dispatchers.Default) { parseBackup(text.removePrefix("﻿")) }) {
                is BackupParseResult.Valid -> _pendingRestore.value = result.contents
                is BackupParseResult.Rejected -> showMessage(
                    string(if (result.problem == BackupProblem.TooNew) R.string.restore_too_new else R.string.restore_invalid),
                    string(R.string.try_again),
                    isError = true,
                    action = retry(FilePicker.Restore),
                )
            }
        }
    }

    /** Não há nenhuma app para abrir o seletor de ficheiros: mostra o erro do exportar / ler. */
    fun pickerUnavailable(picker: FilePicker) = when (picker) {
        FilePicker.Export -> showMessage(string(R.string.export_failed), string(R.string.try_again), isError = true, action = retry(picker))
        FilePicker.Restore -> showMessage(string(R.string.restore_unreadable), string(R.string.try_again), isError = true, action = retry(picker))
    }

    fun cancelRestore() {
        _pendingRestore.value = null
    }

    /**
     * Confirmado: repõe tudo numa só escrita, com o loading-data à vista pelo menos [minShownMs]
     * (a animação inteira dele, que depende do texto; ver ui/settings/LoadingDataOverlay.kt).
     */
    fun confirmRestore(minShownMs: Long = MinRestoreMs) {
        val contents = _pendingRestore.value ?: return
        _pendingRestore.value = null
        _restoring.value = true
        viewModelScope.launch {
            val started = SystemClock.elapsedRealtime()
            val ok = try {
                repository.restore(contents)
                // Uma cópia com uma semana de progresso volta a tornar elegível o keep-your-progress-safe.
                prompts.dataRestored(contents)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            val left = minShownMs - (SystemClock.elapsedRealtime() - started)
            if (left > 0) delay(left)
            _restoring.value = false
            if (ok) {
                showMessage(string(R.string.restore_done))
            } else {
                showMessage(string(R.string.restore_failed), string(R.string.try_again), isError = true, action = retry(FilePicker.Restore))
            }
        }
    }

    companion object {
        const val MaxCaffeine = 99

        /** Mínimo de reserva para o loading-data (a app passa o tempo real da animação). */
        const val MinRestoreMs = 3020L
    }
}

/** Que seletor de ficheiros abrir. */
enum class FilePicker { Export, Restore }

private fun appVersionName(context: Context): String =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
