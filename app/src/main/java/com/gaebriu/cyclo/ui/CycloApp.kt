package com.gaebriu.cyclo.ui

import com.gaebriu.cyclo.ui.dictation.DictationFailure
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalView
import com.gaebriu.cyclo.ui.haptics.CycloHaptics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.gaebriu.cyclo.data.logsFor
import com.gaebriu.cyclo.data.sleepMeterStart
import com.gaebriu.cyclo.ui.main.SleepLogSheet
import com.gaebriu.cyclo.R
import com.gaebriu.cyclo.data.FilePicker
import com.gaebriu.cyclo.data.PromptRules
import com.gaebriu.cyclo.reminder.BedtimeReminder
import com.gaebriu.cyclo.reminder.CycloSync
import com.gaebriu.cyclo.reminder.LogSleepReminder
import com.gaebriu.cyclo.reminder.HydrationReminder
import com.gaebriu.cyclo.ui.effects.CoverDrag
import com.gaebriu.cyclo.ui.components.rememberPressState
import com.gaebriu.cyclo.ui.main.CoverChrome
import com.gaebriu.cyclo.ui.main.CoverChromeLayer
import com.gaebriu.cyclo.ui.main.LocalCoverChrome
import com.gaebriu.cyclo.ui.screens.IntroSwipe
import com.gaebriu.cyclo.ui.screens.PagePosition
import com.gaebriu.cyclo.ui.screens.introSwipeDecision
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import com.gaebriu.cyclo.ui.effects.LocalCoverDrag
import androidx.compose.runtime.mutableFloatStateOf
import com.gaebriu.cyclo.ui.notifications.rememberNotificationAccess
import com.gaebriu.cyclo.ui.components.BottomSheetHost
import com.gaebriu.cyclo.ui.components.CycloBigSheet
import com.gaebriu.cyclo.ui.settings.LoadingDataOverlay
import com.gaebriu.cyclo.ui.settings.loadingDataBlur
import com.gaebriu.cyclo.ui.settings.rememberLoadingDataState
import com.gaebriu.cyclo.widget.BedtimeWidgets
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.gaebriu.cyclo.data.CycloViewModel
import com.gaebriu.cyclo.data.RoutineDraft
import com.gaebriu.cyclo.ui.components.CycloMessageBar
import androidx.compose.runtime.CompositionLocalProvider
import com.gaebriu.cyclo.ui.effects.BackGestureVelocity
import com.gaebriu.cyclo.ui.effects.Backdrop
import com.gaebriu.cyclo.ui.effects.LocalBackdrop
import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import com.gaebriu.cyclo.ui.effects.ScreenCrossfade
import com.gaebriu.cyclo.ui.effects.ScreenCrossfadeOverlay
import com.gaebriu.cyclo.ui.effects.LocalScreenCrossfade
import com.gaebriu.cyclo.ui.effects.backdropSource
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.withTimeoutOrNull
import com.gaebriu.cyclo.ui.effects.rememberBackdropLayer
import com.gaebriu.cyclo.ui.settings.SettingsScreen
import com.gaebriu.cyclo.ui.settings.UpdateUi
import com.gaebriu.cyclo.ui.screens.Introduction0Screen
import com.gaebriu.cyclo.update.CycloUpdates
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import com.gaebriu.cyclo.ui.time.ProvideTimeFormat
import com.gaebriu.cyclo.ui.effects.MeasureRendering
import com.gaebriu.cyclo.ui.effects.StaggeredReveal
import com.gaebriu.cyclo.ui.effects.rememberPowerSaveMode
import com.gaebriu.cyclo.ui.main.FeedRevealItems
import com.gaebriu.cyclo.ui.main.MainActions
import com.gaebriu.cyclo.ui.main.MainScreen
import com.gaebriu.cyclo.ui.main.ArchivedRoutinesScreen

import com.gaebriu.cyclo.ui.screens.IntroductionFlow
import com.gaebriu.cyclo.ui.screens.IntroductionMode
import com.gaebriu.cyclo.ui.theme.CycloColors
import com.gaebriu.cyclo.ui.theme.CycloDimens
import com.gaebriu.cyclo.ui.theme.CycloMotion
import com.gaebriu.cyclo.ui.theme.CycloSprings
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** O que está por cima do Feed: nada, o tutorial ou o editor de rotinas. */
private const val OverlayNone = 0
private const val OverlayTutorial = 1
private const val OverlayEditor = 2
private const val OverlaySettings = 3

/** A primeira abertura depois de uma atualização: o Introduction 0 e, sozinho, o Feed. */
private const val OverlayUpdated = 4

/** A quanto do fim (em ecrãs) uma passagem ainda se agarra com um toque; menos do que isto já assentou. */
private const val CoverCatchMin = 0.02f

/** As Archived routines (Cyclo 3.2.9): sobem como as definições. */
private const val OverlayArchive = 5

/**
 * A app: o Feed e as rotinas guardadas por baixo e, por cima, o tutorial (só até ser feito), o
 * editor de rotinas (Introduction 2 a 5, ao criar ou editar) ou as definições.
 *
 * - O que está por cima sobe de baixo e desce para sair, como o Introduction 1 sobre o 0: o Feed
 *   recua por baixo (zoom out, desfoque e véu escuro) e volta a avançar quando ele desce.
 * - No fim do tutorial, o Introduction 7 desce e o Feed aparece com a sua entrada em cascata
 *   (o mesmo acontece ao abrir a app depois do tutorial). Só acontece uma vez por sessão.
 * - No primeiro passo do editor, e nas definições, o gesto de voltar faz o ecrã descer a seguir ao dedo.
 * - As horas seguem o formato escolhido nas definições ou, sem escolha, o do sistema.
 * - Sem animações, os movimentos passam a fades.
 *
 * Só se mostra depois de os dados estarem lidos (o ecrã de abertura espera, ver MainActivity).
 */
@Composable
fun CycloApp(viewModel: CycloViewModel) {
    // Desempenho (Cyclo 3.2.9): o registo do dia e o histórico ficam à parte do resto dos dados. Um
    // toque no "+" só muda o registo: quem o lê é o Feed ([dayLog], [history]), e este ecrã, o
    // MainScreen e as definições não se recompõem. [data] vem sem eles (ver [withoutLogs]): o que
    // precisar deles fora da composição usa [latestData].
    val allData = viewModel.data.collectAsState()
    val settledData by remember { derivedStateOf(structuralEqualityPolicy()) { allData.value?.withoutLogs() } }
    val dayLog by remember { derivedStateOf(structuralEqualityPolicy()) { allData.value?.dailyLog } }
    val history by remember { derivedStateOf(structuralEqualityPolicy()) { allData.value?.history.orEmpty() } }
    val data = settledData ?: return

    /** Os dados completos (com o registo e o histórico), lidos sem os seguir: callbacks e efeitos. */
    fun latestData() = viewModel.data.value ?: data
    val message by viewModel.message.collectAsState()
    // "Reduce motion": o mesmo que as animações do sistema desligadas (basta uma das duas).
    val effects = LocalVisualEffects.current.let { if (data.reduceMotion) it.copy(animationsEnabled = false) else it }
    val scope = rememberCoroutineScope()
    val view = LocalView.current

    // O tutorial decide-se uma vez, ao abrir: a marca "feito" é escrita no Introduction 6, mas o
    // tutorial continua até ao fim do 7.
    // Depois de uma atualização (o versionCode guardado é outro), a primeira abertura mostra o
    // Introduction 0 e passa sozinha para o Feed, sem o tutorial. Só com o tutorial já feito: numa
    // instalação nova vale o tutorial. Os dados não mudam.
    val context = LocalContext.current
    val versionCode = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode.toInt() }.getOrDefault(0)
    }
    val justUpdated = data.onboarded && data.lastRunVersion != versionCode
    var overlay by rememberSaveable {
        mutableIntStateOf(
            when {
                !data.onboarded -> OverlayTutorial
                justUpdated -> OverlayUpdated
                else -> OverlayNone
            },
        )
    }
    var overlayOpen by rememberSaveable { mutableStateOf(!data.onboarded || justUpdated) }
    // action-menu-log-sleep aberto (pedido pelo "Log sleep" da Tracking).
    var sleepSheetOpen by rememberSaveable { mutableStateOf(false) }
    // Esta versão já abriu: guarda-se logo (um arranque normal a seguir não volta a mostrar nada).
    LaunchedEffect(versionCode) {
        if (data.lastRunVersion != versionCode) viewModel.markVersionSeen(versionCode)
    }
    // Cada abertura do editor tem uma chave nova, para começar sempre do zero.
    var editorKey by rememberSaveable { mutableLongStateOf(0L) }
    var editorRoutineId by rememberSaveable { mutableLongStateOf(-1L) }

    // cover: 0 = nada por cima, 1 = o que está por cima tapa tudo.
    // As duas páginas são uma fita (Fase 3): a que abre empurra o ecrã principal para cima, sem se
    // sobreporem, e fechar é o mesmo caminho ao contrário. Um só valor, do dedo, da mola e do voltar.
    val cover = remember { PagePosition(if (overlayOpen) 1f else 0f, scope) }
    val coverNow: () -> Float = { cover.value }
    // Em ecrãs de taxa adaptável (Android 15+), uma vista do tamanho do ecrã que só muda propriedades
    // de camadas (a translação do ecrã de cima) vota a categoria NORMAL, 60 Hz: o Compose só pede
    // HIGH quando uma camada muda de sítio ou de tamanho na disposição. Com as texturas desligadas o
    // deslize ficava a 60 Hz. Enquanto se move, pede-se HIGH; parado, nada (o ecrã pode descer).
    val coverMoving by remember { derivedStateOf { cover.running || cover.dragging } }

    fun openOverlay(kind: Int) {
        val fresh = overlay == OverlayNone
        overlay = kind
        overlayOpen = true
        scope.launch {
            // Compor a página é o fotograma mais pesado: a mola só arranca com ela desenhada.
            if (fresh) repeat(2) { withFrameNanos { } }
            if (overlayOpen && !cover.dragging) cover.springTo(1f, CycloMotion.ScreenRiseSpring)
        }
    }

    fun closeOverlay(velocity: Float = cover.velocity) {
        if (!overlayOpen) return
        // Do tutorial e da saudação, o ecrã principal ainda não existe: compõe-se antes de se mexerem.
        val composesMain = overlay == OverlayTutorial || overlay == OverlayUpdated
        overlayOpen = false
        if (composesMain) {
            scope.launch {
                repeat(2) { withFrameNanos { } }
                if (!overlayOpen && !cover.dragging) cover.springTo(0f, CycloMotion.ScreenRiseSpring, velocity)
            }
        } else {
            cover.springTo(0f, CycloMotion.ScreenRiseSpring, velocity)
        }
    }
    // A página que fechou deixa de existir quando já não se vê e a mola assentou.
    LaunchedEffect(Unit) {
        snapshotFlow { !overlayOpen && cover.value <= 0f && !cover.running && !cover.dragging }.collect { if (it) overlay = OverlayNone }
    }

    // As páginas que se levam com o dedo e com o voltar (o tutorial e a saudação não).
    val pageOver by remember { derivedStateOf { overlay == OverlayEditor || overlay == OverlaySettings || overlay == OverlayArchive } }

    // A página de cima levada pelo dedo (Cyclo 3.1, ver CoverDrag): as Settings, o arquivo e o primeiro
    // passo do editor. Fechar volta sempre à página de onde se abriu (o MainScreen não mudou por baixo).
    // Também se agarra a meio do caminho, a abrir ou a fechar, e para os dois lados.
    val coverDrag = remember {
        object : CoverDrag {
            private var from = 1f

            override fun start(): Boolean {
                if (!pageOver) return false
                cover.grab()
                from = cover.value
                return true
            }

            override fun drag(screens: Float) = cover.moveTo((from - screens).coerceIn(0f, 1f))

            override fun release(screensPerSecond: Float) {
                // A mesma decisão das Introduction: um lançamento para baixo, ou passar de metade.
                // Um toque que a agarrou sem a arrastar não muda nada: segue para onde ia.
                val held = abs(cover.value - from) < CoverCatchMin && abs(screensPerSecond) < CoverCatchMin
                val close = if (held) !overlayOpen else introSwipeDecision(1f - cover.value, screensPerSecond) > 0
                overlayOpen = !close
                cover.springTo(if (close) 0f else 1f, CycloMotion.ScreenRiseSpring, -screensPerSecond)
            }
        }
    }
    val catchZone by rememberUpdatedState(with(LocalDensity.current) {
        (WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().coerceAtLeast(CycloDimens.MinBottomInset) + CycloDimens.RoundButtonSize).toPx()
    })
    val coverCatch = remember {
        IntroSwipe(object : IntroSwipe.Target {
            /** Só agarra uma passagem a meio, fora dos botões; parada, os gestos são de cada página. */
            override fun catches(fromBottom: Float) =
                cover.running && fromBottom > catchZone && abs(cover.value - (if (overlayOpen) 1f else 0f)) > CoverCatchMin

            override fun begin() = cover.running && coverDrag.start()
            override fun drag(pages: Float) = coverDrag.drag(-pages)
            override fun release(pagesPerSecond: Float) = coverDrag.release(-pagesPerSecond)
        })
    }
    // As faixas e os botões durante a passagem: os mesmos, a transformarem-se (ver CoverChrome).
    val leadingPress = rememberPressState()
    val trailingPress = rememberPressState()
    val animated by rememberUpdatedState(effects.animationsEnabled)
    val coverBetween by remember { derivedStateOf { animated && pageOver && cover.value > 0f && cover.value < 1f } }
    val coverChrome = remember { CoverChrome(coverNow, { overlayOpen }, { coverBetween }, leadingPress, trailingPress) }

    // Entrada do Feed: uma vez por sessão, quando ele fica à vista pela primeira vez.
    var revealPlayed by rememberSaveable { mutableStateOf(false) }
    val reveal = remember { StaggeredReveal(FeedRevealItems.Count, startRevealed = revealPlayed) }
    val glow = remember { Animatable(if (revealPlayed) 1f else 0f) }
    // Um toque já acabou a entrada depressa (ver hurryReveal, mais abaixo).
    var revealHurried by remember { mutableStateOf(false) }
    val feedVisible = !((overlay == OverlayTutorial || overlay == OverlayUpdated) && overlayOpen)
    LaunchedEffect(feedVisible) {
        if (feedVisible && !revealPlayed) {
            revealPlayed = true
            // Cyclo 3.2.1: o relógio da entrada só arranca depois de o Feed estar desenhado (dois
            // fotogramas). O primeiro é o mais pesado (compor o Feed inteiro, preparar os efeitos):
            // se a mola já estivesse a correr, saltava logo no início o tempo que ele demorou.
            repeat(2) { withFrameNanos { } }
            // Uma só composição (Beta 2.2, como o "Hello!" e o brilho do Introduction 0): o brilho
            // nasce numa mola e os blocos só começam quando ele já vai a [FeedRevealGlowStart],
            // entrando sobre a luz a crescer. Antes eram dois relógios lançados juntos.
            // Um toque nos dois primeiros fotogramas já mandou o brilho ao fim (ver hurryReveal).
            val full = effects.animationsEnabled
            if (!revealHurried) launch { glow.animateTo(1f, (if (full) CycloSprings.FeedGlow else CycloSprings.Reveal).float) }
            // Sem as animações completas, a luz e os blocos aparecem num só fade.
            if (full) snapshotFlow { glow.value }.first { it >= CycloMotion.FeedRevealGlowStart }
            reveal.play(stagger = full)
        }
    }
    // Cyclo 3.2.6: um toque a meio da entrada (scroll, menu, mini-menu) acaba-a depressa. Enquanto
    // ela corre, o Feed muda a cada fotograma e nada se reaproveita: o desfoque do menu, o recuo
    // das definições e o scroll refaziam tudo por cima da entrada, e perdiam fotogramas.
    val hurryReveal = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            // Só observa (passagem Initial, sem consumir): o toque continua para quem o tratar.
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!revealHurried && revealPlayed && !(reveal.finished && glow.value >= 1f)) {
                revealHurried = true
                scope.launch { glow.animateTo(1f, CycloSprings.RevealHurry.float) }
                scope.launch { reveal.hurry() }
            }
        }
    }

    fun openEditor(routineId: Long) {
        editorRoutineId = routineId
        editorKey += 1
        openOverlay(OverlayEditor)
    }

    // Seletores de ficheiros do sistema e a autorização de notificações. Ficam aqui (e não nas
    // definições) porque o "Try again" da barra de baixo pode abri-los depois de as fechar.
    val exportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
        viewModel::exportTo,
    )
    // Muitos gestores de ficheiros marcam o .json como octet-stream: aceitam-se os dois.
    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), viewModel::readBackup)
    fun openPicker(picker: FilePicker) {
        try {
            when (picker) {
                FilePicker.Export -> exportPicker.launch(viewModel.backupFileName())
                FilePicker.Restore -> restorePicker.launch(arrayOf("application/json", "application/octet-stream", "text/plain"))
            }
        } catch (e: ActivityNotFoundException) {
            viewModel.pickerUnavailable(picker)
        }
    }
    LaunchedEffect(viewModel) { viewModel.pickerRequests.collect { openPicker(it) } }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Os interruptores dos lembretes ("Bedtime" e "Log sleep", nas definições e no Introduction 6)
    // mostram-se ligados só com a autorização dada (da app e do canal); volta a ver-se ao regressar à
    // app (pode ter sido tirada nas definições do sistema), e os lembretes reagendam-se se mudou.
    val notifications = rememberNotificationAccess {
        CycloSync.apply(context, latestData(), animateWidgets = false)
    }

    // O lápis do widget: abre o editor dessa rotina (com o tutorial feito e se ela ainda existir).
    val editRequest by viewModel.editRequest.collectAsState()
    LaunchedEffect(editRequest) {
        val id = editRequest ?: return@LaunchedEffect
        viewModel.consumeEditRequest()
        if (latestData().onboarded && overlay != OverlayTutorial && latestData().routines.any { it.id == id }) openEditor(id)
    }

    // A notificação do "Log sleep" (Beta 2.3): a Tracking com o action-menu-log-sleep aberto (só se o
    // sono de hoje ainda não estiver registado). Com as definições ou o editor por cima, descem
    // primeiro (como o lápis do widget); depois de uma atualização, o "Hello!" acaba primeiro. No
    // tutorial não faz nada (ainda não há lembretes).
    // Num arranque a frio pela notificação, o ecrã principal já nasce na Tracking.
    val startOnTracking = remember { viewModel.logSleepRequest.value && data.onboarded && !justUpdated }
    var trackingRequest by rememberSaveable { mutableIntStateOf(if (startOnTracking) 1 else 0) }
    // Um só coletor (e não um LaunchedEffect com o pedido como chave): consumir o pedido mudava a
    // chave e cancelava a espera pela descida das definições, e a folha não chegava a abrir.
    LaunchedEffect(viewModel) {
        viewModel.logSleepRequest.collect { requested ->
            if (!requested) return@collect
            if (!latestData().onboarded || overlay == OverlayTutorial) {
                viewModel.consumeLogSleepRequest()
                return@collect
            }
            snapshotFlow { overlay == OverlayUpdated && overlayOpen }.first { !it }
            viewModel.consumeLogSleepRequest()
            if (pageOver) closeOverlay()
            // Sempre um pedido novo: se o ecrã principal já nasceu na Tracking, não muda nada; se foi
            // reposto de um estado guardado (o processo morreu em segundo plano), vai para lá.
            trackingRequest += 1
            // A folha sobe com o ecrã de cima já a meio da descida (não por cima dele).
            snapshotFlow { cover.value }.first { it <= CoverDownForSheet }
            if (latestData().logsFor(java.time.LocalDate.now()).current.sleep == null) sleepSheetOpen = true
        }
    }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                // Atualizações no GitHub: uma vez por arranque a frio (voltar à app não volta a verificar).
                CycloUpdates.checkIfDue(context)
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val reminderOn = data.bedtimeReminder && notifications.isAllowed(BedtimeReminder.ChannelId)
    val logSleepOn = data.logSleepReminder && notifications.isAllowed(LogSleepReminder.ChannelId)
    val hydrationOn = data.hydrationReminder && notifications.isAllowed(HydrationReminder.ChannelId)

    /**
     * Os interruptores dos lembretes nas definições. Desligar é logo; ligar pede o que faltar
     * ([NotificationAccess.request]). Recusado: fica desligado e a barra diz "Allow notifications
     * to turn this on." (o Introduction 6, esse, não diz nada).
     */
    fun toggleReminder(channelId: String, on: Boolean, set: (Boolean) -> Unit) {
        if (on) {
            set(false)
            return
        }
        notifications.request(channelId) { allowed ->
            if (allowed) {
                set(true)
                // A preferência "Bedtime" costuma já estar ligada (é o valor por omissão): gravar o
                // mesmo valor não muda o DataStore e o CycloSync não reagendava. Agenda-se aqui.
                CycloSync.refresh(context)
            } else {
                viewModel.notificationsDenied()
            }
        }
    }

    /** "Add as a widget": pede ao lançador para fixar o Routine Widget da rotina [routineId]. */
    fun pinWidget(routineId: Long) {
        if (!BedtimeWidgets.requestPin(context, routineId)) viewModel.widgetPinUnsupported()
    }

    /** "Add as a widget" do menu do Wake Time do Feed: o Wake Time Widget. */
    fun pinWakeWidget() {
        if (!BedtimeWidgets.requestPinWakeTime(context)) viewModel.widgetPinUnsupported()
    }

    /** "Add to clock app" (Cyclo 3.2.9): "Try again" volta a enviar a mesma rotina. */
    fun sendToClock(routine: com.gaebriu.cyclo.data.Routine) {
        viewModel.clockResult(com.gaebriu.cyclo.reminder.ClockApp.send(context, routine)) { sendToClock(routine) }
    }

    // A mensagem "Defaults restored" dos Card buttons (Cyclo 3.4.2): sai se um botão mudar, mesmo que as
    // definições tenham fechado e voltado a abrir entretanto.
    var cardRestoredId by remember { mutableLongStateOf(-1L) }
    val undoLabel = stringResource(R.string.undo)

    // A rotina acabada de repor do arquivo (entra com zoom nas rotinas guardadas).
    var restoredId by rememberSaveable { mutableLongStateOf(-1L) }

    val gitHubUrl = stringResource(R.string.github_url)
    val pendingRestore by viewModel.pendingRestore.collectAsState()
    val restoring by viewModel.restoring.collectAsState()

    val actions = remember(viewModel) {
        MainActions(
            onCreateRoutine = { openEditor(-1L) },
            onEditRoutine = { openEditor(it.id) },
            onDeleteRoutine = viewModel::deleteRoutine,
            onToggleRoutine = { viewModel.setRoutineActive(it.id, !it.active) },
            onAddWidget = { routine -> pinWidget(routine.id) },
            onAddWakeWidget = { pinWakeWidget() },
            onAddToClock = { sendToClock(it) },
            onArchiveRoutine = viewModel::archiveRoutine,
            onOpenArchive = { openOverlay(OverlayArchive) },
            onAddSpoken = viewModel::addSpokenRoutine,
            onUndoSpoken = viewModel::removeRoutine,
            onCannotListen = { viewModel.cannotListen(micDenied = it == DictationFailure.MicDenied) },
            onCaffeineChange = viewModel::changeCaffeine,
            onWaterChange = viewModel::changeWater,
            onToggleFactor = viewModel::toggleFactor,
            onMoodChange = viewModel::setMood,
            onOpenSettings = { openOverlay(OverlaySettings) },
            onReorderRoutines = { ordered -> viewModel.reorderRoutines(ordered.map { it.id }) },
            onReorderFeed = viewModel::setFeedOrder,
            onLogSleep = { sleepSheetOpen = true },
            onDismissPrompt = viewModel::dismissPrompt,
            // Como ligar o interruptor nas definições: pede a autorização que faltar.
            onTurnOnBedtimeReminder = { toggleReminder(BedtimeReminder.ChannelId, false, viewModel::setBedtimeReminder) },
            onTurnOnHydrationReminder = { toggleReminder(HydrationReminder.ChannelId, false, viewModel::setHydrationReminder) },
        )
    }
    val promptMemory by viewModel.promptMemory.collectAsState()

    // Tracking: o dia conta como "aberto" quando a app está à frente depois da hora de acordar de
    // hoje. Vê-se ao voltar à frente e a cada minuto enquanto se vê (a hora pode passar com a app
    // aberta). Só a atividade marca: widgets e alarmes não abrem a app.
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // Cyclo 3.2.6: a primeira gravação do dia espera pelo fim da entrada do Feed (antes caía
            // a meio dela, e o Feed inteiro recompunha-se durante a animação).
            snapshotFlow { reveal.progress(FeedRevealItems.Count - 1) >= 1f }.first { it }
            while (true) {
                viewModel.markOpened()
                delay(OpenedCheckMs)
            }
        }
    }

    val bottomInset = maxOf(
        CycloDimens.MinBottomInset,
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
    )
    // O Feed só precisa de existir quando se vê (durante o tutorial está todo tapado).
    val showMain by remember { derivedStateOf { (overlay != OverlayTutorial && overlay != OverlayUpdated) || !overlayOpen || coverNow() < 1f } }

    // O new-update-group das definições: a versão nova (se houver e não tiver sido fechada nesta
    // abertura da app, Cyclo 3.2.3). O botão abre a página dela no GitHub, onde se descarrega (Cyclo 2.0).
    val availableUpdate by CycloUpdates.available.collectAsState()
    val updateDismissedTag by viewModel.updateDismissedTag.collectAsState()
    val updateUi = availableUpdate
        ?.takeIf { it.tag != updateDismissedTag }
        ?.let { UpdateUi(it.tag, hasApk = it.apkUrl != null) }
    // As texturas que se devem desenhar agora: a escolha do utilizador, menos a pausa da poupança de bateria.
    val powerSave by rememberPowerSaveMode()
    val texturesActive = data.advancedTextures && !(data.pauseInBatterySaver && powerSave)
    val slowVerdict by viewModel.slowRendering.verdict.collectAsState()
    val runningSlow by rememberUpdatedState(slowVerdict == true && texturesActive)
    // Os prompts do topo das definições (o new-update-group, o keep-your-progress-safe e o cyclo-running-slow).
    // O keep-your-progress-safe conta os dias com registos: lê os dados completos num estado derivado,
    // que só muda o ecrã quando a lista de prompts muda (e só é lido com as definições abertas).
    val updateShown by rememberUpdatedState(updateUi != null)
    val latestPromptMemory by rememberUpdatedState(promptMemory)
    val settingsPrompts by remember {
        derivedStateOf(structuralEqualityPolicy()) {
            allData.value?.let { PromptRules.settings(updateShown, it, latestPromptMemory, com.gaebriu.cyclo.BuildConfig.VERSION_CODE, runningSlow) }.orEmpty()
        }
    }

    // Tudo o que fica por baixo da barra de baixo (undo-action), que o desfoca.
    val screens = rememberBackdropLayer()
    // loading-data: o ecrã por baixo dele desfoca-se a si próprio, em tempo real, com o véu.
    // Beta 2.4: os dados voltaram (o texto começa a sair e a barra diz "Your data is back"): o
    // háptico de confirmação acompanha esse momento. Num erro a barra já toca o de recusa.
    val loadingData = rememberLoadingDataState(restoring) {
        if (viewModel.message.value?.isError == false) CycloHaptics.confirm(view)
    }

    // "Advanced textures" e língua: o ecrã antigo dissolve-se no novo (ver ScreenCrossfade).
    val crossfade = remember { ScreenCrossfade() }
    // O desenho que está a valer. O interruptor segue a preferência guardada; o desenho muda por
    // baixo da fotografia do ecrã, e o interruptor fica fora dela (keepLive): continua a deslizar, vivo.
    var appliedTextures by remember { mutableStateOf(texturesActive) }
    // O botão do cyclo-running-slow: o cartão acaba de sair antes da fotografia (senão ficava lá um fantasma).
    var slowPromptLeaving by remember { mutableStateOf(false) }
    LaunchedEffect(texturesActive) {
        val target = texturesActive
        // A poupança de bateria também tira o cartão, se ele estiver à vista.
        val pausedUnderPrompt = powerSave && slowVerdict == true && overlay == OverlaySettings
        // O que se mediu era com as texturas: sem elas (ou em pausa), recomeça do zero.
        if (!target) viewModel.slowRendering.reset()
        if (target == appliedTextures) return@LaunchedEffect
        if (slowPromptLeaving || pausedUnderPrompt) {
            slowPromptLeaving = false
            delay((PromptLeaveMs * motionScale(context)).toLong())
        }
        crossfade.run(screens, keepLive = true) { appliedTextures = target }
    }
    MeasureRendering(
        viewModel.slowRendering,
        enabled = texturesActive && appliedTextures && !crossfade.running &&
            promptMemory.slowDismissedVersion < com.gaebriu.cyclo.BuildConfig.VERSION_CODE,
    )
    val appEffects = remember(effects, appliedTextures) { effects.copy(advancedTextures = appliedTextures) }

    // A língua dos textos que se veem: a mudança de língua espera por ela antes de desvanecer.
    val localeTag by rememberUpdatedState(stringResource(R.string.locale_tag))
    fun changeLanguage(language: com.gaebriu.cyclo.ui.i18n.AppLanguage) {
        scope.launch {
            // Primeiro o menu acaba de fechar; a fotografia é do ecrã das definições parado.
            delay((MenuCloseSettleMs * motionScale(context)).toLong())
            val before = localeTag
            crossfade.run(
                screens,
                ready = { withTimeoutOrNull(LanguageChangeTimeoutMs) { snapshotFlow { localeTag }.first { it != before } } },
            ) { com.gaebriu.cyclo.ui.i18n.AppLanguage.set(context, language) }
        }
    }

    CompositionLocalProvider(LocalVisualEffects provides appEffects, LocalScreenCrossfade provides crossfade) {
    ProvideTimeFormat(data.use24Hour) {
    Box(modifier = Modifier.fillMaxSize().background(CycloColors.Background)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .backdropSource(screens)
                .loadingDataBlur(loadingData, effects),
        ) {
        // A fita: o ecrã principal e a página de cima, um a seguir ao outro. É o que as faixas e os
        // botões da passagem desfocam.
        val strip = rememberBackdropLayer()
        CompositionLocalProvider(LocalCoverChrome provides coverChrome) {
        Box(modifier = Modifier.fillMaxSize().then(with(coverCatch) { Modifier.introSwipe() }).backdropSource(strip)) {
        if (showMain) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        // Todo tapado (editor ou definições abertos): não se desenha, mas fica composto
                        // (mantém a página e o scroll). Antes continuava a desenhar-se por baixo, com o
                        // desfoque do ecrã inteiro, e pesava em cada frame das definições.
                        // Quem sobe é o conteúdo dele (MainScreen); a fila de baixo fica no sítio.
                        alpha = if (coverNow() >= 1f) 0f else 1f
                    }
                    // Tapado pelo tutorial ou pelo editor: fica fora do alcance do TalkBack.
                    .then(if (overlayOpen) Modifier.clearAndSetSemantics { } else Modifier)
                    .then(hurryReveal),
            ) {
                MainScreen(
                    data = data,
                    dailyLog = { dayLog },
                    history = { history },
                    actions = actions,
                    reveal = reveal,
                    glow = { glow.value },
                    promptMemory = promptMemory,
                    bedtimeReminderOn = reminderOn,
                    hydrationReminderOn = hydrationOn,
                    trackingRequest = trackingRequest,
                    messageShown = message != null,
                    restoredId = restoredId,
                    covered = coverNow,
                )
            }
        }

        // Vem DEPOIS do Feed (para ter prioridade sobre o voltar das rotinas guardadas) e ANTES do
        // editor: no primeiro passo, o gesto de voltar faz o editor descer a seguir ao dedo. Os passos
        // seguintes e os menus abertos têm os seus próprios gestos, declarados depois (com prioridade).
        // key: depois do tutorial ou de uma atualização, o Feed só se compõe mais tarde e registava-se depois
        // deste gesto (ganha o último): voltar mexia nas páginas por baixo em vez de fechar o editor.
        key(showMain) {
            PredictiveBackHandler(enabled = pageOver && overlayOpen) { progress ->
                // Beta 2.2: o mesmo alcance das páginas e, ao largar, a velocidade do dedo.
                val gesture = BackGestureVelocity()
                cover.grab()
                try {
                    progress.collect { event ->
                        gesture.add(event.progress)
                        cover.moveTo(1f - event.progress * CycloMotion.PageBackReach)
                    }
                    closeOverlay(-gesture.progressPerSecond * CycloMotion.PageBackReach)
                } catch (e: CancellationException) {
                    cover.springTo(1f, CycloMotion.ScreenRiseSpring, -gesture.progressPerSecond * CycloMotion.PageBackReach)
                }
            }
        }

        if (overlay != OverlayNone) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // Taxa alta só enquanto se move (passa para as camadas lá dentro); Default = sem voto.
                    .preferredFrameRate(if (coverMoving) FrameRateCategory.High else FrameRateCategory.Default)
                    .graphicsLayer {
                        val c = coverNow()
                        if (effects.animationsEnabled) {
                            translationY = (1f - c) * size.height
                        } else {
                            alpha = c
                        }
                    },
            ) {
            CompositionLocalProvider(LocalCoverDrag provides if (pageOver) coverDrag else null) {
                if (overlay == OverlayUpdated) {
                    // Depois de uma atualização: a saudação do Introduction 0 e, no fim dela, o ecrã
                    // desce e o Feed aparece com a sua entrada. Voltar salta a espera.
                    Introduction0Screen(
                        standalone = true,
                        onRevealed = {
                            scope.launch {
                                delay(CycloMotion.AllSetHoldMs)
                                closeOverlay()
                            }
                        },
                    )
                    BackHandler(enabled = overlayOpen) { closeOverlay() }
                } else if (overlay == OverlayTutorial) {
                    IntroductionFlow(
                        mode = IntroductionMode.Tutorial,
                        nextRoutineNumber = data.routines.size + 1,
                        onSave = { draft, reminders, onSaved, onFailed ->
                            viewModel.addRoutine(draft, onboarding = reminders, onSaved = onSaved, onFailed = onFailed)
                        },
                        onFinished = { closeOverlay() },
                        cardButtons = data.cardButtons,
                        onAddWidget = { pinWidget(nextRoutineId(data)) },
                        notifications = notifications,
                    )
                } else if (overlay == OverlayArchive) {
                    ArchivedRoutinesScreen(
                        archived = data.archived,
                        onClose = { closeOverlay() },
                        onDelete = viewModel::deleteArchived,
                        onRestore = { routine ->
                            // A página fecha e a rotina entra com zoom no fim das rotinas guardadas.
                            restoredId = routine.id
                            viewModel.restoreArchived(routine) { closeOverlay() }
                        },
                    )
                } else if (overlay == OverlaySettings) {
                    SettingsScreen(
                        data = data,
                        reminderOn = reminderOn,
                        onSetUse24Hour = viewModel::setUse24Hour,
                        onSetAge = viewModel::setAge,
                        onSetChronotype = viewModel::setChronotype,
                        onSetFallAsleep = viewModel::setFallAsleep,
                        onToggleReminder = { toggleReminder(BedtimeReminder.ChannelId, reminderOn, viewModel::setBedtimeReminder) },
                        logSleepOn = logSleepOn,
                        onToggleLogSleep = { toggleReminder(LogSleepReminder.ChannelId, logSleepOn, viewModel::setLogSleepReminder) },
                        hydrationOn = hydrationOn,
                        onToggleHydration = { toggleReminder(HydrationReminder.ChannelId, hydrationOn, viewModel::setHydrationReminder) },
                        autoBackupOn = data.autoBackup,
                        onToggleAutoBackup = { viewModel.setAutoBackup(!data.autoBackup) },
                        reminderAsks = !notifications.isPermissionGranted(),
                        onExport = { openPicker(FilePicker.Export) },
                        onRestore = { openPicker(FilePicker.Restore) },
                        onOpenGitHub = {
                            try {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(gitHubUrl))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            } catch (e: ActivityNotFoundException) {
                                viewModel.gitHubOpenFailed()
                            }
                        },
                        onSetLanguage = ::changeLanguage,
                        onSetAdvancedTextures = viewModel::setAdvancedTextures,
                        onSetPauseInBatterySaver = viewModel::setPauseInBatterySaver,
                        onSetReduceMotion = viewModel::setReduceMotion,
                        onSetCardButtons = viewModel::setCardButtons,
                        onSetRemoveOneTime = viewModel::setRemoveOneTime,
                        onCardButtonsRefused = { viewModel.showMessage(it, isError = true, shakes = true) },
                        onCardButtonsRestored = { text, undo -> cardRestoredId = viewModel.showMessage(text, undoLabel, action = undo) },
                        onCardButtonsChanged = { viewModel.dismissMessage(cardRestoredId) },
                        onClose = { closeOverlay() },
                        update = updateUi,
                        onUpdateOpen = {
                            availableUpdate?.let { update ->
                                if (!CycloUpdates.openReleasePage(context, update)) viewModel.gitHubOpenFailed()
                            }
                        },
                        onUpdateDismiss = { availableUpdate?.let { viewModel.dismissUpdate(it.tag) } },
                        prompts = settingsPrompts,
                        // "Turn on automatic backups": o mesmo do interruptor (Settings → Data).
                        onBackupTurnOn = { viewModel.setAutoBackup(true) },
                        // "Turn off advanced textures": o mesmo do interruptor (Settings → Appearance).
                        onTexturesTurnOff = {
                            slowPromptLeaving = true
                            viewModel.setAdvancedTextures(false)
                        },
                        onPromptDismiss = viewModel::dismissPrompt,
                    )
                } else {
                    key(editorKey) {
                        val editing = data.routines.firstOrNull { it.id == editorRoutineId }
                        IntroductionFlow(
                            mode = IntroductionMode.Editor,
                            initial = editing?.let {
                                RoutineDraft(it.name, it.wakeHour, it.wakeMinute, it.repeat, it.daysMask)
                            },
                            nextRoutineNumber = data.routines.size + 1,
                            onSave = { draft, _, onSaved, onFailed ->
                                if (editing != null) {
                                    viewModel.updateRoutine(editing.id, draft, onSaved, onFailed)
                                } else {
                                    viewModel.addRoutine(draft, onboarding = null, onSaved = onSaved, onFailed = onFailed)
                                }
                            },
                            onFinished = { closeOverlay() },
                            onClose = { closeOverlay() },
                            cardButtons = data.cardButtons,
                            onAddWidget = { pinWidget(editing?.id ?: nextRoutineId(data)) },
                        )
                    }
                }
            }
            }
        }
        }

        CompositionLocalProvider(LocalBackdrop provides Backdrop.of(strip)) {
            CoverChromeLayer(
                chrome = coverChrome,
                topExtra = (WindowInsets.statusBars.asPaddingValues().calculateTopPadding() - 24.dp).coerceAtLeast(0.dp),
                bottomInset = bottomInset,
            )
        }
        }

        }

        // A fotografia do ecrã durante a passagem das texturas ou da língua (por baixo da barra de
        // baixo, das folhas e do loading-data, que continuam vivos).
        ScreenCrossfadeOverlay(crossfade)

        // Barra de baixo (undo-action): por cima da barra de navegação (ou do indicador / "Done"
        // quando o tutorial ou o editor estão por cima). Desfoca o que está por trás.
        CompositionLocalProvider(LocalBackdrop provides Backdrop.of(screens)) {
            // "Restore my data": a cópia é válida; só se repõe depois de confirmar (action-menu-big).
            // Fechar a folha (arrastar, tocar fora, voltar) desiste sem mudar nada.
            BottomSheetHost(
                visible = pendingRestore != null,
                onDismiss = viewModel::cancelRestore,
                bottomMargin = bottomInset,
            ) {
                // Cyclo 3.2.9 (action-menu-big 91:48): os dois textos do Figma e "Export first", que
                // abre a exportação sem fechar a folha (o restauro continua à espera).
                CycloBigSheet(
                    title = stringResource(R.string.restore_sheet_title),
                    texts = listOf(
                        stringResource(R.string.restore_sheet_text_1),
                        stringResource(R.string.restore_sheet_text_2),
                    ),
                    extra = {
                        com.gaebriu.cyclo.ui.components.CycloSecondaryButton(
                            text = stringResource(R.string.restore_sheet_export),
                            onClick = { openPicker(FilePicker.Export) },
                        )
                    },
                    buttonText = stringResource(R.string.restore_sheet_confirm),
                    onButtonClick = {
                        viewModel.confirmRestore(com.gaebriu.cyclo.ui.settings.loadingDataMinMs(context.getString(R.string.restore_loading)))
                    },
                )
            }
            BackHandler(enabled = pendingRestore != null) { viewModel.cancelRestore() }

            // action-menu-log-sleep (Componentes 5, 2013:40): "Log sleep" na Tracking. A bola começa
            // na média dos últimos 30 dias (com 7 noites ou mais) ou em "Really well"; "Done" regista o
            // sono de hoje (uma vez por dia) e o prompt sai. Fechar a folha não regista nada.
            SleepLogSheet(
                visible = sleepSheetOpen,
                start = remember(sleepSheetOpen) {
                    val today = java.time.LocalDate.now()
                    latestData().logsFor(today).let { sleepMeterStart(it.history, it.current, today) }
                },
                bottomMargin = bottomInset,
                onDismiss = { sleepSheetOpen = false },
                onDone = { quality ->
                    sleepSheetOpen = false
                    viewModel.logSleep(quality)
                },
            )
            BackHandler(enabled = sleepSheetOpen) { sleepSheetOpen = false }

            LoadingDataOverlay(loadingData)

            CycloMessageBar(
                // Durante o loading-data, a mensagem espera que ele comece a sair.
                message = if (loadingData.holdsMessages) null else message,
                onDismiss = viewModel::dismissMessage,
                bottomMargin = bottomInset + CycloDimens.Spacing +
                    CycloDimens.RoundButtonSize,
            )
        }
    }
    }
    }
}

/**
 * Os dados sem o registo do dia nem o histórico: mudam só quando muda outra coisa (rotinas,
 * definições). O registo e o histórico chegam ao Feed por outro caminho (ver CycloApp).
 */
private fun com.gaebriu.cyclo.data.CycloData.withoutLogs() = copy(dailyLog = null, history = emptyList())

/** O action-menu-log-sleep pedido pela notificação abre quando o ecrã de cima já desceu até aqui. */
private const val CoverDownForSheet = 0.5f

/** De quanto em quanto tempo, com a app à frente, se vê se o dia de hoje já conta como aberto. */
private const val OpenedCheckMs = 60_000L

/** Quanto um menu das definições leva a fechar antes da fotografia da mudança de língua. */
private const val MenuCloseSettleMs = 320L

/** A escala das animações da app (ver MotionScale): as esperas acompanham as molas, que também escalam. */
private fun motionScale(context: android.content.Context): Float =
    com.gaebriu.cyclo.ui.effects.animatorScale(context.contentResolver).let { if (it > 0f) it else 1f }

/** O tempo de um prompt sair do lugar ([CycloSprings.CardCollapse]). */
private const val PromptLeaveMs = 450L

/** Se a língua nova não chegar a tempo (não devia), a fotografia desvanece na mesma. */
private const val LanguageChangeTimeoutMs = 1_500L

/**
 * O id que a próxima rotina nova vai ter (o repositório dá o maior + 1). O "Add as a widget" do
 * Introduction 5 fixa o widget antes de a rotina ser guardada; se ela não chegar a ser guardada,
 * o widget mostra a próxima rotina a acordar.
 */
// Cyclo 3.2.9: os ids também não se repetem com os do arquivo (o mesmo de CycloRepository.nextId).
private fun nextRoutineId(data: com.gaebriu.cyclo.data.CycloData): Long =
    maxOf(data.routines.maxOfOrNull { it.id } ?: 0L, data.archived.maxOfOrNull { it.id } ?: 0L) + 1L


/** Quanto o editor desce com o gesto de voltar completo (o resto faz a mola ao largar). */

