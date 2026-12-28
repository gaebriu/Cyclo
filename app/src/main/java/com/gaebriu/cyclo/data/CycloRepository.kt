package com.gaebriu.cyclo.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.gaebriu.cyclo.ui.routine.RepeatOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

private val Context.cycloDataStore: DataStore<Preferences> by preferencesDataStore(name = "cyclo")

private val OnboardedKey = booleanPreferencesKey("onboarded")
private val RoutinesKey = stringPreferencesKey("routines")

/** As rotinas arquivadas (Cyclo 3.2.9), no mesmo JSON das rotinas. */
private val ArchivedKey = stringPreferencesKey("archived_routines")
private val DailyLogKey = stringPreferencesKey("daily_log")

/** Sem valor guardado, as horas seguem o formato do sistema. */
private val Use24HourKey = booleanPreferencesKey("use_24_hour")

/** "Advanced textures"; sem valor guardado, ligadas. */
private val AdvancedTexturesKey = booleanPreferencesKey("advanced_textures")

// Perfil de sono e lembretes (definições). Sem valor guardado, valem os de omissão do Figma.
private val AgeKey = intPreferencesKey("age")
private val ChronotypeKey = stringPreferencesKey("chronotype")
private val FallAsleepKey = stringPreferencesKey("fall_asleep")
private val BedtimeReminderKey = booleanPreferencesKey("bedtime_reminder")

/** O lembrete "Log sleep" (Beta 2.3); sem valor guardado, desligado. */
private val LogSleepReminderKey = booleanPreferencesKey("log_sleep_reminder")

/** A ordem dos blocos do Feed: os nomes separados por vírgulas (sem valor = a do Figma). */
private val FeedOrderKey = stringPreferencesKey("feed_order")

/** A ordem dos cartões da Tracking: os nomes separados por vírgulas (sem valor = a do Figma). */
private val TrackingOrderKey = stringPreferencesKey("tracking_order")

/** O histórico (Beta 2.0): os registos dos dias que já passaram, em JSON (ver [CycloData.history]). */
private val HistoryKey = stringPreferencesKey("history")

/** O versionCode da última abertura (ver [CycloData.lastRunVersion]). */
private val LastRunVersionKey = intPreferencesKey("last_run_version")

/** "Pause in battery saver" (Cyclo 3.4.1); sem valor guardado, ligado. Fica no aparelho. */
private val PauseInBatterySaverKey = booleanPreferencesKey("pause_in_battery_saver")
private val ReduceMotionKey = booleanPreferencesKey("reduce_motion")

/** O lembrete "Hydration" (Cyclo 3.1); sem valor guardado, desligado. */
private val HydrationReminderKey = booleanPreferencesKey("hydration_reminder")

/** Os botões do cartão das rotinas (Cyclo 3.4.2): os nomes separados por vírgulas. */
private val CardButtonsKey = stringPreferencesKey("card_buttons")

/** "Remove one-time routines" (Cyclo 3.4.2); sem valor guardado, desligado. */
private val RemoveOneTimeKey = booleanPreferencesKey("remove_one_time")

/** O último dia tratado pelo [oneTimeSweep] (aaaa-mm-dd). Fica no aparelho. */
private val OneTimeCheckedKey = stringPreferencesKey("one_time_checked")

/** "Automatic backups" (Cyclo 3.1); sem valor guardado, desligado. Fica no aparelho. */
private val AutoBackupKey = booleanPreferencesKey("auto_backup")

// A "unified_view" das versões anteriores fica esquecida no DataStore: o Feed e a Tracking são um só
// desde a Cyclo 3.1 e já nada a lê.

/**
 * O último texto lido de uma chave e o que deu (Cyclo 3.1, desempenho): cada escrita (um toque no
 * "+") volta a emitir os dados todos, e antes isso lia de novo um ano de histórico em JSON. Com o
 * mesmo texto, devolve a MESMA lista: quem compara (remember, distinctUntilChanged) pára logo.
 */
private class ParseMemo<T>(private val parse: (String) -> T) {
    private var text: String? = null
    private var value: T? = null

    @Synchronized
    fun of(json: String): T {
        val cached = value
        if (cached != null && json == text) return cached
        return parse(json).also {
            text = json
            value = it
        }
    }
}

private val HistoryMemo = ParseMemo(::parseHistory)
private val RoutinesMemo = ParseMemo(::parseRoutines)
private val ArchivedMemo = ParseMemo(::parseRoutines)
private val FeedOrderMemo = ParseMemo(::parseFeedOrder)
private val TrackingOrderMemo = ParseMemo(::parseTrackingOrder)

/** O DataStore da app (um só por processo: o lembrete e o widget também o leem). */
internal val Context.cycloStore: DataStore<Preferences> get() = applicationContext.cycloDataStore

/**
 * Onde a app guarda os dados (DataStore). As rotinas e o registo do dia vão em JSON; os enums
 * guardam-se pelo nome, para não se baralharem se a ordem mudar.
 *
 * As escritas lançam exceção quando falham: quem chama mostra o erro (undo-action com "Try again").
 */
class CycloRepository(context: Context) {
    private val store = context.applicationContext.cycloDataStore

    val data: Flow<CycloData> = store.data
        // Ficheiro ilegível: começa do zero em vez de rebentar.
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { prefs ->
            CycloData(
                onboarded = prefs[OnboardedKey] ?: false,
                routines = prefs[RoutinesKey]?.let(RoutinesMemo::of).orEmpty(),
                archived = prefs.archived(),
                dailyLog = prefs[DailyLogKey]?.let(::parseDailyLog),
                use24Hour = prefs[Use24HourKey],
                advancedTextures = prefs[AdvancedTexturesKey] ?: true,
                pauseInBatterySaver = prefs[PauseInBatterySaverKey] ?: true,
                reduceMotion = prefs[ReduceMotionKey] ?: false,
                age = prefs[AgeKey]?.takeIf { it in AgeRange },
                chronotype = prefs[ChronotypeKey]
                    ?.let { name -> Chronotype.entries.firstOrNull { it.name == name } }
                    ?: Chronotype.Hummingbird,
                fallAsleep = prefs[FallAsleepKey]
                    ?.let { name -> FallAsleepTime.entries.firstOrNull { it.name == name } }
                    ?: FallAsleepTime.Fifteen,
                bedtimeReminder = prefs[BedtimeReminderKey] ?: true,
                logSleepReminder = prefs[LogSleepReminderKey] ?: false,
                hydrationReminder = prefs[HydrationReminderKey] ?: false,
                autoBackup = prefs[AutoBackupKey] ?: false,
                feedOrder = prefs[FeedOrderKey]?.let(FeedOrderMemo::of) ?: DefaultFeedOrder,
                trackingOrder = prefs[TrackingOrderKey]?.let(TrackingOrderMemo::of) ?: DefaultTrackingOrder,
                history = prefs.history(),
                lastRunVersion = prefs[LastRunVersionKey],
                cardButtons = prefs[CardButtonsKey]?.let { parseCardButtons(it.split(',')) } ?: DefaultCardButtons,
                removeOneTime = prefs[RemoveOneTimeKey] ?: false,
            )
        }
        // Ler e montar os dados (JSON) fora da thread principal: antes, cada escrita lia-os nela.
        .flowOn(Dispatchers.Default)

    /** Guarda o formato das horas escolhido nas definições (fica até ser mudado outra vez). */
    suspend fun setUse24Hour(use24Hour: Boolean) {
        store.edit { prefs -> prefs[Use24HourKey] = use24Hour }
    }

    suspend fun setAdvancedTextures(on: Boolean) {
        store.edit { prefs -> prefs[AdvancedTexturesKey] = on }
    }

    suspend fun setPauseInBatterySaver(on: Boolean) {
        store.edit { prefs -> prefs[PauseInBatterySaverKey] = on }
    }

    suspend fun setReduceMotion(on: Boolean) {
        store.edit { prefs -> prefs[ReduceMotionKey] = on }
    }

    suspend fun setCardButtons(buttons: List<CardAction>) {
        store.edit { prefs -> prefs.setCardButtons(buttons) }
    }

    /** Ligar marca o dia de hoje como tratado: nada sai neste momento (ver [oneTimeSweep]). */
    suspend fun setRemoveOneTime(on: Boolean) {
        store.edit { prefs -> prefs.setRemoveOneTime(on) }
    }

    /** Tira as "Only once" cujo dia já acabou, se a opção estiver ligada ([oneTimeSweep]). */
    suspend fun sweepOneTime() {
        store.edit { prefs ->
            if (prefs[RemoveOneTimeKey] != true) return@edit
            val routines = prefs.routines()
            val today = LocalDate.now()
            val checked = prefs[OneTimeCheckedKey]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            val kept = oneTimeSweep(routines, checked, today, ZoneId.systemDefault()) ?: return@edit
            if (kept.size != routines.size) prefs.setRoutines(kept)
            prefs[OneTimeCheckedKey] = today.toString()
        }
    }

    suspend fun setHydrationReminder(on: Boolean) {
        store.edit { prefs -> prefs[HydrationReminderKey] = on }
    }

    suspend fun setAutoBackup(on: Boolean) {
        store.edit { prefs -> prefs[AutoBackupKey] = on }
    }

    suspend fun setAge(age: Int) {
        require(age in AgeRange)
        store.edit { prefs -> prefs[AgeKey] = age }
    }

    suspend fun setChronotype(chronotype: Chronotype) {
        store.edit { prefs -> prefs[ChronotypeKey] = chronotype.name }
    }

    suspend fun setFallAsleep(time: FallAsleepTime) {
        store.edit { prefs -> prefs[FallAsleepKey] = time.name }
    }

    suspend fun setBedtimeReminder(on: Boolean) {
        store.edit { prefs -> prefs[BedtimeReminderKey] = on }
    }

    suspend fun setLogSleepReminder(on: Boolean) {
        store.edit { prefs -> prefs[LogSleepReminderKey] = on }
    }

    /** Guarda a nova ordem das rotinas (arrastadas nas rotinas guardadas), pelos ids. */
    suspend fun reorderRoutines(ids: List<Long>) {
        store.edit { prefs ->
            val routines = prefs.routines()
            val position = ids.withIndex().associate { (i, id) -> id to i }
            // As que não vieram na lista (ex.: criadas entretanto) ficam no fim, pela ordem que tinham.
            prefs.setRoutines(routines.sortedBy { position[it.id] ?: (ids.size + routines.indexOf(it)) })
        }
    }

    /** Guarda a nova ordem dos blocos do Feed. */
    suspend fun setFeedOrder(order: List<FeedSection>) {
        store.edit { prefs -> prefs[FeedOrderKey] = normalizeFeedOrder(order).joinToString(",") { it.name } }
    }

    /** Guarda o versionCode desta abertura (ver [CycloData.lastRunVersion]). */
    suspend fun setLastRunVersion(versionCode: Int) {
        store.edit { prefs -> prefs[LastRunVersionKey] = versionCode }
    }

    /**
     * Repõe uma cópia já validada ([parseBackup]), numa só escrita: ou entra tudo, ou nada.
     * Substitui as rotinas e o registo do dia; as definições que a cópia não traz ficam como estão.
     * O tutorial fica dado como feito (quem repõe já está dentro da app).
     * As preferências do aparelho (formato das horas, língua, "Advanced textures", "Pause in battery
     * saver", "Automatic backups",
     * os interruptores dos lembretes) nunca mudam aqui.
     */
    suspend fun restore(contents: BackupContents) {
        store.edit { prefs ->
            prefs[OnboardedKey] = true
            prefs.setRoutinesOnly(contents.routines)
            // Cyclo 3.2.9: o arquivo é substituído também (uma cópia sem ele deixa-o vazio), para os
            // ids das rotinas repostas nunca chocarem com os das arquivadas que já cá estavam.
            prefs.setArchived(contents.archived.orEmpty())
            val log = contents.dailyLog
            if (log != null) prefs[DailyLogKey] = log.toJson() else prefs.remove(DailyLogKey)
            contents.age?.let { prefs[AgeKey] = it }
            contents.chronotype?.let { prefs[ChronotypeKey] = it.name }
            contents.fallAsleep?.let { prefs[FallAsleepKey] = it.name }
            // Cyclo 3.2.2: os interruptores dos lembretes já não vêm na cópia (ficam os do aparelho).
            contents.feedOrder?.let { order -> prefs[FeedOrderKey] = normalizeFeedOrder(order).joinToString(",") { it.name } }
            contents.trackingOrder?.let { order -> prefs[TrackingOrderKey] = normalizeTrackingOrder(order).joinToString(",") { it.name } }
            // Cyclo 3.4.2: uma cópia sem estes campos repõe os de omissão.
            prefs.setCardButtons(contents.cardButtons)
            prefs.setRemoveOneTime(contents.removeOneTime)
            // Cópias sem histórico (formato 1, antes da Beta 2.0) não apagam o que já há.
            contents.history?.let { prefs.setHistory(it) }
        }
    }

    /**
     * Guarda uma rotina nova. A do tutorial ([onboarding] não null) marca-o como feito e guarda os
     * dois lembretes escolhidos no Introduction 6, tudo na MESMA escrita (ou entra tudo, ou nada).
     *
     * @param anchorMillis ver [Routine.anchorMillis]: agora, ou o fim da véspera do dia pedido por voz.
     * @return o id da rotina nova.
     */
    suspend fun addRoutine(draft: RoutineDraft, onboarding: OnboardingReminders?, anchorMillis: Long): Long {
        var id = 0L
        store.edit { prefs ->
            val routines = prefs.routines()
            id = prefs.nextId()
            prefs.setRoutines(routines + draft.toRoutine(id, anchorMillis))
            if (onboarding != null) {
                prefs[OnboardedKey] = true
                prefs[BedtimeReminderKey] = onboarding.bedtime
                prefs[LogSleepReminderKey] = onboarding.logSleep
                prefs[HydrationReminderKey] = onboarding.hydration
            }
        }
        return id
    }

    /** Muda o que se escolheu numa rotina já guardada (ligada ou desligada, fica como estava). */
    suspend fun updateRoutine(id: Long, draft: RoutineDraft, nowMillis: Long) {
        store.edit { prefs ->
            val routines = prefs.routines()
            prefs.setRoutines(
                // Uma "Only once" pode sair (oneTimeSweep) com o editor aberto: guardar volta a pô-la.
                if (routines.none { it.id == id }) routines + draft.toRoutine(id, nowMillis)
                else routines.map { if (it.id == id) draft.toRoutine(id, it.copy(repeat = draft.repeat).renewedAnchor(nowMillis)).copy(active = it.active) else it },
            )
        }
    }

    suspend fun setRoutineActive(id: Long, active: Boolean, nowMillis: Long) {
        store.edit { prefs ->
            prefs.setRoutines(
                prefs.routines().map {
                    // Ao ligar, uma "Show just this once" volta a valer para a próxima hora de acordar.
                    if (it.id == id) it.copy(active = active, anchorMillis = if (active) it.renewedAnchor(nowMillis) else it.anchorMillis) else it
                },
            )
        }
    }

    suspend fun deleteRoutine(id: Long) {
        store.edit { prefs -> prefs.setRoutines(prefs.routines().filterNot { it.id == id }) }
    }

    /** Volta a pôr uma rotina apagada no mesmo lugar (o "Undo"). */
    suspend fun restoreRoutine(routine: Routine, index: Int) {
        store.edit { prefs ->
            val current = prefs.routines()
            val sameId = current.firstOrNull { it.id == routine.id }
            // Já lá está (dois "Undo" seguidos): nada a fazer.
            if (sameId == routine) return@edit
            // Entretanto criou-se outra rotina com o mesmo id (os ids novos são o maior + 1): a
            // apagada volta com um id novo, em vez de substituir a nova.
            val restored = if (sameId != null || prefs.archived().any { it.id == routine.id }) routine.copy(id = prefs.nextId()) else routine
            val routines = current.toMutableList()
            routines.add(index.coerceIn(0, routines.size), restored)
            prefs.setRoutines(routines)
        }
    }

    /**
     * Arquiva uma rotina (Cyclo 3.2.9): sai da lista (para o resto da app é como se fosse apagada) e
     * passa para o topo do arquivo, na mesma escrita.
     */
    suspend fun archiveRoutine(id: Long) {
        store.edit { prefs ->
            val routine = prefs.routines().firstOrNull { it.id == id } ?: return@edit
            prefs.setRoutines(prefs.routines().filterNot { it.id == id })
            prefs.setArchived(listOf(routine) + prefs.archived().filterNot { it.id == id })
        }
    }

    /** O "Undo" de arquivar: sai do arquivo e volta ao mesmo lugar da lista. */
    suspend fun unarchiveRoutine(routine: Routine, index: Int) {
        store.edit { prefs ->
            if (prefs.routines().any { it.id == routine.id }) return@edit
            prefs.setArchived(prefs.archived().filterNot { it.id == routine.id })
            val routines = prefs.routines().toMutableList()
            routines.add(index.coerceIn(0, routines.size), routine)
            prefs.setRoutines(routines)
        }
    }

    /** "Add back" do arquivo: a rotina volta para o fim da lista, como estava (ligada ou desligada). */
    suspend fun restoreArchived(id: Long) {
        store.edit { prefs ->
            val routine = prefs.archived().firstOrNull { it.id == id } ?: return@edit
            prefs.setArchived(prefs.archived().filterNot { it.id == id })
            prefs.setRoutines(prefs.routines().filterNot { it.id == id } + routine)
        }
    }

    /** Apaga de vez uma rotina arquivada. */
    suspend fun deleteArchived(id: Long) {
        store.edit { prefs -> prefs.setArchived(prefs.archived().filterNot { it.id == id }) }
    }

    /** O "Undo" de apagar uma arquivada: volta ao mesmo lugar do arquivo. */
    suspend fun restoreDeletedArchived(routine: Routine, index: Int) {
        store.edit { prefs ->
            val archived = prefs.archived()
            if (archived.any { it.id == routine.id }) return@edit
            val restored = if (prefs.routines().any { it.id == routine.id }) routine.copy(id = prefs.nextId()) else routine
            prefs.setArchived(archived.toMutableList().apply { add(index.coerceIn(0, size), restored) })
        }
    }

    /**
     * Muda o registo de hoje. Se o guardado for de outro dia, passa para o histórico na MESMA escrita
     * (nunca se perde um dia) e começa um novo.
     */
    suspend fun updateDailyLog(today: LocalDate, change: (DailyLog) -> DailyLog) {
        store.edit { prefs ->
            // O mesmo arrumo que quem lê usa (resolveDayLogs): o toque cai sempre no registo que o
            // Feed mostra. Um registo guardado à frente do dia da Cyclo (as rotinas mudaram depois
            // da meia-noite) junta-se à noite certa, em vez de continuar escondido até acordar.
            val history = prefs.history()
            val logs = resolveDayLogs(prefs[DailyLogKey]?.let(::parseDailyLog), history, today)
            if (logs.history != history) prefs.setHistory(logs.history)
            prefs[DailyLogKey] = change(logs.current).toJson()
        }
    }
}

/**
 * Os lembretes escolhidos no Introduction 6 do tutorial (Beta 2.3; "Hydration" desde a Cyclo 3.1).
 * Guardam-se todos, mesmo desligados: quem salta a página fica com as notificações desligadas.
 */
data class OnboardingReminders(val bedtime: Boolean, val logSleep: Boolean, val hydration: Boolean = false)

private fun RoutineDraft.toRoutine(id: Long, nowMillis: Long) = Routine(
    id = id,
    name = name,
    wakeHour = wakeHour,
    wakeMinute = wakeMinute,
    repeat = repeat,
    daysMask = daysMask,
    active = true,
    anchorMillis = nowMillis,
)

private fun MutablePreferences.setCardButtons(buttons: List<CardAction>) {
    this[CardButtonsKey] = buttons.joinToString(",") { it.name }
}

private fun MutablePreferences.setRemoveOneTime(on: Boolean) {
    this[RemoveOneTimeKey] = on
    if (on) this[OneTimeCheckedKey] = LocalDate.now().toString() else remove(OneTimeCheckedKey)
}

private fun Preferences.routines(): List<Routine> = this[RoutinesKey]?.let(RoutinesMemo::of).orEmpty()

private fun Preferences.archived(): List<Routine> = this[ArchivedKey]?.let(ArchivedMemo::of).orEmpty()

/** O id de uma rotina nova: depois do maior das rotinas E do arquivo (Cyclo 3.2.9). */
private fun Preferences.nextId(): Long = maxOf(routines().maxOfOrNull { it.id } ?: 0L, archived().maxOfOrNull { it.id } ?: 0L) + 1L

private fun MutablePreferences.setArchived(routines: List<Routine>) {
    if (routines.isEmpty()) remove(ArchivedKey) else this[ArchivedKey] = routinesToJson(routines).toString()
}


private fun Preferences.history(): List<DailyLog> = this[HistoryKey]?.let(HistoryMemo::of).orEmpty()

/** Guarda o histórico: um registo por data (o mais recente ganha), do mais antigo ao mais recente. */
private fun MutablePreferences.setHistory(logs: List<DailyLog>) {
    val byDate = LinkedHashMap<LocalDate, DailyLog>()
    logs.forEach { byDate[it.date] = it }
    this[HistoryKey] = historyToJson(byDate.values.sortedBy { it.date }).toString()
}

private fun parseHistory(json: String): List<DailyLog> = runCatching {
    val array = JSONArray(json)
    List(array.length()) { i -> array.optJSONObject(i)?.let(::parseDailyLogObject) }.filterNotNull()
}.getOrDefault(emptyList())

private fun parseTrackingOrder(text: String): List<TrackingSection> =
    normalizeTrackingOrder(text.split(',').mapNotNull { name -> TrackingSection.entries.firstOrNull { it.name == name.trim() } })

/**
 * Guarda as rotinas. Na mesma escrita (beta-3.0 refeita), se as rotinas novas puserem o dia da Cyclo
 * antes do registo guardado (ex.: rotina criada ou ligada depois da meia-noite para essa manhã), o
 * registo junta-se já à noite certa ([healAheadLog]); senão, sem mais nenhuma escrita até acordar, o
 * que se marcou de madrugada passava para o dia novo. A reposição de uma cópia não usa isto.
 */
private fun MutablePreferences.setRoutines(routines: List<Routine>) {
    setRoutinesOnly(routines)
    healAheadLog(this[DailyLogKey]?.let(::parseDailyLog), history(), cycloDay(routines, LocalDateTime.now()))?.let { logs ->
        setHistory(logs.history)
        this[DailyLogKey] = logs.current.toJson()
    }
}

private fun MutablePreferences.setRoutinesOnly(routines: List<Routine>) {
    this[RoutinesKey] = routinesToJson(routines).toString()
}

private fun parseRoutines(json: String): List<Routine> = runCatching {
    val array = JSONArray(json)
    List(array.length()) { i ->
        val o = array.getJSONObject(i)
        Routine(
            id = o.getLong("id"),
            name = o.getString("name"),
            wakeHour = o.getInt("wakeHour"),
            wakeMinute = o.getInt("wakeMinute"),
            repeat = runCatching { RepeatOption.valueOf(o.getString("repeat")) }.getOrDefault(RepeatOption.JustOnce),
            daysMask = o.optInt("daysMask", 0),
            active = o.optBoolean("active", true),
            anchorMillis = o.optLong("anchor", 0L),
        )
    }
}.getOrDefault(emptyList())

/** Os nomes que esta versão conhece, pela ordem guardada, completados com os que faltam. */
private fun parseFeedOrder(text: String): List<FeedSection> =
    normalizeFeedOrder(text.split(',').mapNotNull { name -> FeedSection.entries.firstOrNull { it.name == name.trim() } })

private fun DailyLog.toJson(): String = dailyLogToJson(this).toString()

private fun parseDailyLog(json: String): DailyLog? = runCatching { JSONObject(json) }.getOrNull()?.let(::parseDailyLogObject)

private fun parseDailyLogObject(o: JSONObject): DailyLog? = runCatching {
    val factors = o.optJSONArray("factors")
    val caffeine = o.optInt("caffeine", 0)
    val factorSet = buildSet {
        if (factors != null) {
            for (i in 0 until factors.length()) {
                runCatching { SleepFactor.valueOf(factors.getString(i)) }.getOrNull()?.let(::add)
            }
        }
    }
    DailyLog(
        date = LocalDate.parse(o.getString("date")),
        caffeine = caffeine,
        factors = factorSet,
        mood = o.optDouble("mood", 0.5).toFloat(),
        caffeineTimes = parseCaffeineTimes(o, caffeine),
        factorTimes = parseFactorTimes(o, factorSet),
        // Registos de antes da Beta 2.0 não têm o campo: contam como abertos (ver DailyLog.opened).
        opened = o.optBoolean("opened", true),
        sleep = parseSleepQuality(o),
        water = parseWater(o),
        waterTimes = parseWaterTimes(o, parseWater(o)),
    )
}.getOrNull()
