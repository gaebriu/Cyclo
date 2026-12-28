package com.gaebriu.cyclo.ui.main

import java.time.ZoneId
import androidx.compose.runtime.mutableLongStateOf
import com.gaebriu.cyclo.data.RoutineDraft
import com.gaebriu.cyclo.ui.dictation.DictationFailure
import androidx.compose.ui.platform.LocalWindowInfo
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import com.gaebriu.cyclo.ui.components.AnchoredMenuHost
import com.gaebriu.cyclo.ui.components.ActionMenuItem
import com.gaebriu.cyclo.ui.components.CycloActionMenu

import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.gaebriu.cyclo.R
import com.gaebriu.cyclo.data.CycloData
import com.gaebriu.cyclo.data.DailyLog
import com.gaebriu.cyclo.data.CycloPrompt
import com.gaebriu.cyclo.data.PromptMemory
import com.gaebriu.cyclo.data.FeedSection
import com.gaebriu.cyclo.data.Routine
import com.gaebriu.cyclo.data.SleepFactor
import com.gaebriu.cyclo.ui.effects.BackGestureVelocity
import com.gaebriu.cyclo.ui.effects.Backdrop
import com.gaebriu.cyclo.ui.effects.LocalBackdrop
import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import com.gaebriu.cyclo.ui.effects.StaggeredReveal
import com.gaebriu.cyclo.ui.effects.backdropSource
import com.gaebriu.cyclo.ui.effects.chromeHidden
import com.gaebriu.cyclo.ui.effects.rememberChromeHide
import com.gaebriu.cyclo.ui.effects.trackChromeHide
import com.gaebriu.cyclo.ui.effects.sideBySidePage
import com.gaebriu.cyclo.ui.effects.rememberBackdropLayer
import com.gaebriu.cyclo.ui.effects.staggeredReveal
import com.gaebriu.cyclo.ui.haptics.CycloHaptics
import com.gaebriu.cyclo.ui.theme.CycloColors
import com.gaebriu.cyclo.ui.theme.CycloDimens
import com.gaebriu.cyclo.ui.theme.CycloMotion
import com.gaebriu.cyclo.ui.theme.CycloSprings
import com.gaebriu.cyclo.ui.theme.rubberBand
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** O que o Feed e as rotinas guardadas podem pedir. */
class MainActions(
    val onCreateRoutine: () -> Unit,
    val onEditRoutine: (Routine) -> Unit,
    val onDeleteRoutine: (Routine) -> Unit,
    val onToggleRoutine: (Routine) -> Unit,
    /** "Add as a widget" de uma rotina guardada: pede ao ecrã principal para fixar o widget dela. */
    val onAddWidget: (Routine) -> Unit,
    /** "Add as a widget" do menu do Wake Time do Feed: fixa o Wake Time Widget. */
    val onAddWakeWidget: () -> Unit,
    /** "Add to clock app" do more-b (Cyclo 3.2.9): envia a rotina para a app de relógio. */
    val onAddToClock: (Routine) -> Unit,
    /** "Archive" do more-b (Cyclo 3.2.9). */
    val onArchiveRoutine: (Routine) -> Unit,
    /** "Add from archive" do menu do "+" (Cyclo 3.2.9): abre as Archived routines. */
    val onOpenArchive: () -> Unit,
    /** Guarda a rotina descrita em voz alta (Cyclo 3.4.4): recebe o id dela, já guardada e ao tocar em "Undo". */
    val onAddSpoken: (draft: RoutineDraft, anchorMillis: Long, onSaved: (Long) -> Unit, onUndo: (Long) -> Unit) -> Unit,
    /** Apaga sem mensagem (o "Undo" de "Routine created"). */
    val onUndoSpoken: (Long) -> Unit,
    /** Não dá para ouvir (microfone recusado, ou um telemóvel sem reconhecimento de voz). */
    val onCannotListen: (DictationFailure) -> Unit,
    val onCaffeineChange: (Int) -> Unit,
    /** O "+" e o "−" da água (passos de 250 mL). */
    val onWaterChange: (Int) -> Unit,
    val onToggleFactor: (SleepFactor) -> Unit,
    val onMoodChange: (Float) -> Unit,
    val onOpenSettings: () -> Unit,
    /** Nova ordem das rotinas (arrastadas nas rotinas guardadas). */
    val onReorderRoutines: (List<Routine>) -> Unit,
    /** Nova ordem dos blocos do Feed. */
    val onReorderFeed: (List<FeedSection>) -> Unit,
    /** "Log sleep" do sleep-evaluation-prompt e do action-menu (w/ log sleep): abre o action-menu-log-sleep. */
    val onLogSleep: () -> Unit,
    /** O X de um prompt do Feed (Cyclo 3.2.3, ver [com.gaebriu.cyclo.data.PromptRules]). */
    val onDismissPrompt: (CycloPrompt) -> Unit,
    /** "Turn on reminders" do never-miss-bedtime: liga o lembrete da hora de dormir. */
    val onTurnOnBedtimeReminder: () -> Unit,
    /** "Turn on reminders" do keep-the-water-flowing: liga o lembrete da água. */
    val onTurnOnHydrationReminder: () -> Unit,
)

private const val FeedPage = 0
private const val SavedPage = 1

/** A última página (as rotinas guardadas): desde a Cyclo 3.1 a Tracking vive dentro do Feed. */
private const val LastPage = SavedPage

/**
 * O Feed e as rotinas guardadas, lado a lado (por esta ordem). Só o conteúdo muda entre eles; o
 * brilho do topo, as faixas das bordas e a fila de baixo ([MainBottomBar]) são FIXOS.
 *
 * - Uma só posição contínua ([page], 0 = Feed, 1 = rotinas guardadas) guia tudo: as páginas
 *   (deslizam lado a lado e a que sai escurece um pouco), a pílula da barra de navegação e o brilho
 *   (que se apaga a caminho das rotinas guardadas). Assim, o gesto, o toque na barra e
 *   o voltar são o mesmo movimento.
 * - Swipe: para a esquerda vai para a página seguinte, para a direita para a anterior. A página
 *   segue o dedo sem atraso; para lá das pontas há resistência (rubber band). Ao largar, muda para a
 *   vizinha se passou de metade ou se o lançamento foi rápido; senão volta. A mola
 *   [CycloSprings.Page] parte com a velocidade do dedo. Um háptico marca o momento em que passar
 *   o limite (e voltar atrás dele).
 * - O swipe só começa com um movimento claramente horizontal, fora das zonas de gesto do sistema,
 *   e não com uma pesquisa escrita; o scroll, o medidor de emoções e o arrastar para reordenar ficam
 *   com os seus gestos (consomem-nos primeiro).
 * - Voltar recua uma página a seguir ao gesto (voltar preditivo): rotinas guardadas → Feed (decisão
 *   da Beta 2.0: a pré-visualização mostra a página que vem mesmo); no Feed, sai da app.
 * - O brilho do topo segue a hora do aparelho ([skyColorsAt]) e, ao mudar de página, volta a
 *   crescer e a acender.
 * - A pesquisa (search-box, com duas rotinas ou mais, a andar com a lista) limpa-se ao mudar de página.
 *   Com texto, voltar cancela-a em vez de sair (Cyclo 3.4.3); com o teclado aberto, voltar ou tocar fora
 *   da caixa fecha só o teclado se houver resultados e cancela-a se não houver ([SavedSearch]).
 * - Sem animações no sistema, as páginas trocam com um fade (sem deslizar).
 * - Cyclo 3.1: o Feed e a Tracking são uma só experiência (Feed 2066:259): a barra de navegação
 *   tem só os dois botões (177 dp) e já não há opção para os separar.
 * - Cyclo 3.1: enquanto o dedo arrasta na vertical (para cima ou para baixo), a fila de baixo sai de cena
 *   (ver [ChromeHide]) e voltam ao levantar o dedo.
 *
 * Camadas de fundo (ver effects/Backdrop.kt): o fundo com o brilho fica por baixo de tudo; o
 * conteúdo das páginas fica por baixo das faixas e da fila de baixo.
 *
 * @param reveal entrada em cascata da primeira vez que o Feed aparece (ver [FeedRevealItems]).
 * @param glow de 0 a 1, o brilho do topo a nascer.
 */
/** Quanto se espera, depois de "Routine created", para preparar o ditado sem internet. */
private const val PrepareOfflineMs = 2_500L

/** A sessão (o processo) já mostrou a entrada do estado vazio das rotinas guardadas. */
private object SavedEmptySession {
    @Volatile
    var revealed = false
}

@Composable
fun MainScreen(
    data: CycloData,
    /** O registo do dia e o histórico: só o Feed os lê (um toque no "+" não recompõe este ecrã). */
    dailyLog: () -> DailyLog?,
    history: () -> List<DailyLog>,
    actions: MainActions,
    reveal: StaggeredReveal,
    glow: () -> Float,
    modifier: Modifier = Modifier,
    promptMemory: PromptMemory = PromptMemory(),
    bedtimeReminderOn: Boolean = true,
    hydrationReminderOn: Boolean = true,
    trackingRequest: Int = 0,
    /** A barra de mensagens está à vista, por cima da de navegação: o menu do "+" abre acima dela. */
    messageShown: Boolean = false,
    /** A rotina acabada de repor do arquivo (entra com zoom nas rotinas guardadas, Cyclo 3.2.9). */
    restoredId: Long = -1L,
    /** Quanto o ecrã de cima (editor, definições, arquivo) tapa este: 0 a 1. */
    covered: () -> Float = { 0f },
) {
    val effects = LocalVisualEffects.current
    val density = LocalDensity.current
    val view = LocalView.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    // A página escolhida (guardada ao rodar o ecrã) e a posição contínua das duas. A notificação do
    // "Log sleep" leva ao Feed, onde está o registo do sono desde a Cyclo 3.1.
    var selected by rememberSaveable { mutableIntStateOf(FeedPage) }
    // Limiar fino (Beta 2.2): com o de omissão (0,01 de página) a mola parava ~10 px antes e saltava.
    val page = remember { Animatable(selected.toFloat(), visibilityThreshold = CycloMotion.PageThreshold) }
    // Enquanto o dedo arrasta, a posição está aqui (sem corrotinas a cada movimento).
    var dragging by remember { mutableStateOf(false) }
    var dragPosition by remember { mutableFloatStateOf(0f) }
    val position: () -> Float = { if (dragging) dragPosition else page.value }
    val tab = MainTab.entries[selected.coerceIn(FeedPage, LastPage)]
    // Cyclo 3.1: a fila de baixo sai de cena enquanto o dedo arrasta na vertical.
    val chromeHide = rememberChromeHide()

    var query by rememberSaveable { mutableStateOf("") }
    val search = remember { SavedSearch() }

    // O estado vazio das rotinas guardadas entra em cascata só na primeira vez desta sessão (do
    // processo: voltar a entrar nas rotinas guardadas, rodar ou recriar a atividade não repete).
    val savedEmptyReveal = remember { StaggeredReveal(2, startRevealed = SavedEmptySession.revealed) }
    val onSavedEmptyShown = { SavedEmptySession.revealed = true }
    fun closeSearch() {
        query = ""
        focusManager.clearFocus()
    }
    // O action-menu-from-add-routine (Cyclo 3.2.9) e onde se ancora (o "+", na janela).
    var addMenuOpen by remember { mutableStateOf(false) }
    val addBounds = remember { arrayOf(androidx.compose.ui.geometry.Rect.Zero) }

    // Descrever uma rotina (Cyclo 3.4.4). A rotina nova entra com zoom, como uma reposta do arquivo.
    var describedId by rememberSaveable { mutableLongStateOf(-1L) }
    val defaultName = stringResource(R.string.routine_default_name, data.routines.size + 1)
    val describe = rememberDescribeRoutine(
        onCreate = { spoken ->
            val now = System.currentTimeMillis()
            describedId = AnyNewRoutine
            actions.onAddSpoken(
                RoutineDraft(spoken.name.ifEmpty { defaultName }, spoken.hour, spoken.minute, spoken.repeat, spoken.daysMask),
                spoken.anchorMillis(now, ZoneId.systemDefault()),
                { id ->
                    describedId = id
                    scope.launch {
                        // Depois da festa: se for a primeira, o Android pode perguntar pela língua sem internet.
                        delay(PrepareOfflineMs)
                        prepareOffline()
                    }
                },
                { id -> undo?.invoke(id) ?: actions.onUndoSpoken(id) },
            )
        },
        onRefused = actions.onCannotListen,
    )

    // Uma reposta do arquivo depois de uma descrita: volta a valer a do arquivo.
    LaunchedEffect(restoredId) { describedId = -1L }

    // O frame do Figma tem 24 dp de barra de estado e 48 dp de barra de navegação.
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val topExtra = (statusTop - 24.dp).coerceAtLeast(0.dp)
    val bottomInset = maxOf(
        CycloDimens.MinBottomInset,
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
    )
    val bottomReserve = navigationBarReserve(bottomInset)
    // A caixa de descrever começa em 63 e fica 15 dp acima do X.
    val describeMaxHeight = with(density) { LocalWindowInfo.current.containerSize.height.toDp() } -
        (63.dp + topExtra) - (CycloDimens.Spacing + CycloDimens.RoundButtonSize + bottomInset)
    // As zonas de gesto do sistema (voltar pelas bordas): o swipe não começa lá.
    val gestureInsets = WindowInsets.systemGestures
    val layoutDirection = LocalLayoutDirection.current

    // A hora ao minuto (o HH:mm e as contas do Feed) e a fase do dia (o brilho e a saudação): a fase
    // só muda nas fronteiras das faixas, sem consultar o relógio entretanto (ver rememberDayPhase).
    val now by rememberMinuteClock()
    val phase by rememberDayPhase()
    val sky = phase.sky
    // Transição lenta quando a faixa horária muda.
    val skyTop by animateColorAsState(sky.top, tween(CycloMotion.SkyChangeDurationMs), label = "skyTop")
    val skyBase by animateColorAsState(sky.base, tween(CycloMotion.SkyChangeDurationMs), label = "skyBase")
    // Ao passar de página o brilho encolhe e apaga-se um pouco a meio do caminho e volta a crescer
    // ao assentar (Beta 2.2: segue a MESMA posição contínua das páginas, como a pílula da barra; antes
    // saltava para trás no fotograma da mudança e voltava num relógio próprio, recomeçando do zero
    // em cada mudança rápida). O dedo, o toque na barra e o voltar dão o mesmo movimento.
    val pagePulse: () -> Float = {
        if (!effects.animationsEnabled) 1f else 1f - pageStretch(position())
    }
    var lastTab by remember { mutableStateOf(tab) }
    LaunchedEffect(tab) {
        if (tab == lastTab) return@LaunchedEffect
        lastTab = tab
        // Sair das rotinas guardadas (para qualquer lado: barra, swipe ou voltar) fecha a pesquisa.
        if (tab != MainTab.Saved) closeSearch()
    }

    /** Leva as páginas a [target], a partir de onde estão e com a velocidade que tiverem. */
    fun settleTo(target: Int, velocity: Float = page.velocity) {
        selected = target
        scope.launch {
            if (effects.animationsEnabled) {
                page.animateTo(target.toFloat(), CycloSprings.Page.precise, initialVelocity = velocity)
            } else {
                page.animateTo(target.toFloat(), tween(CycloMotion.TabSwitchDurationMs))
            }
        }
    }

    fun selectTab(target: MainTab) {
        if (target.ordinal != selected) settleTo(target.ordinal)
    }

    // A caixa de descrever está desenhada nas rotinas guardadas: aberta a partir do Feed, a app passa para lá.
    LaunchedEffect(describe.isOpen) {
        if (!describe.isOpen) return@LaunchedEffect
        closeSearch()
        if (selected != SavedPage) settleTo(SavedPage)
    }
    // Outro ecrã por cima (o lápis de um widget, uma notificação) cancela-a.
    LaunchedEffect(describe) {
        snapshotFlow { describe.isOpen && covered() > 0.01f }.collect { if (it) describe.cancel() }
    }

    // Cada novo [trackingRequest] (a notificação do "Log sleep" com a app já aberta) leva as páginas
    // ao Feed, com a mola das páginas, como tocar no separador. Os já tratados não se repetem (nem ao
    // recriar a atividade).
    var handledTrackingRequest by rememberSaveable { mutableIntStateOf(trackingRequest) }
    LaunchedEffect(trackingRequest) {
        if (trackingRequest == handledTrackingRequest) return@LaunchedEffect
        handledTrackingRequest = trackingRequest
        describe.cancel()
        if (selected != FeedPage) settleTo(FeedPage)
    }

    // Voltar: a página anterior entra a seguir ao gesto e, ao largar, a mola acaba (Beta 2.2: com a
    // velocidade do dedo, [BackGestureVelocity]; antes recomeçava parada).
    PredictiveBackHandler(enabled = selected > FeedPage && !dragging) { progress ->
        val from = selected
        val gesture = BackGestureVelocity()
        try {
            progress.collect { event ->
                gesture.add(event.progress)
                page.snapTo(from - event.progress * CycloMotion.PageBackReach)
            }
            settleTo(from - 1, -gesture.progressPerSecond * CycloMotion.PageBackReach)
        } catch (e: CancellationException) {
            settleTo(from, -gesture.progressPerSecond * CycloMotion.PageBackReach)
        }
    }

    // Com uma pesquisa escrita, voltar cancela-a (declarado depois do das páginas, para ter prioridade).
    // Com o teclado aberto, o gesto é dele: fecha-o e os resultados ficam...
    BackHandler(enabled = selected == SavedPage && query.isNotEmpty()) { search.cancel() }
    BackHandler(enabled = describe.isOpen) { describe.cancel() }
    // ...menos sem resultados: aí a app fica com o gesto antes do teclado, para um só cancelar tudo.
    val backBeforeKeyboard = selected == SavedPage && search.focused && search.noResults
    DisposableEffect(view, backBeforeKeyboard) {
        val dispatcher = if (backBeforeKeyboard) view.findOnBackInvokedDispatcher() else null
        val callback = OnBackInvokedCallback { search.cancel() }
        dispatcher?.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_OVERLAY, callback)
        onDispose { dispatcher?.unregisterOnBackInvokedCallback(callback) }
    }

    val searching by rememberUpdatedState(query.isNotBlank() || describe.isOpen)
    val swipeExclusions = remember { PageSwipeExclusions() }
    val swipeCoordinates = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    // O gesto vê os eventos antes dos filhos (passagem Initial), mas só os reclama se ninguém os
    // reclamou: o scroll vertical, o arrastar para reordenar e o medidor de emoções (que tem um
    // limiar menor) consomem-nos primeiro, e o swipe desiste ao ver isso na passagem Final.
    val swipe = Modifier.pointerInput(effects.animationsEnabled) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            // O tamanho lê-se a cada gesto (no início do pointerInput ainda pode ser 0).
            val width = size.width.toFloat()
            if (searching || width <= 0f) return@awaitEachGesture
            val left = gestureInsets.getLeft(this@pointerInput, layoutDirection)
            val right = gestureInsets.getRight(this@pointerInput, layoutDirection)
            if (down.position.x < left || down.position.x > width - right) return@awaitEachGesture
            // Num elemento com gesto horizontal próprio (o medidor de emoções), o gesto é dele.
            val window = swipeCoordinates[0]?.takeIf { it.isAttached }?.localToWindow(down.position)
            if (window != null && swipeExclusions.contains(window)) return@awaitEachGesture
            val slop = viewConfiguration.touchSlop * SwipeSlopFactor

            // 1. Esperar por um movimento claramente horizontal (ou desistir).
            var claimed: PointerInputChange? = null
            while (claimed == null) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                if (!change.pressed) return@awaitEachGesture
                val total = change.position - down.position
                if (abs(total.x) > slop && abs(total.x) > abs(total.y) * HorizontalDominance) {
                    change.consume()
                    claimed = change
                } else {
                    // Os filhos tratam deste evento; se algum o consumir, o gesto é dele.
                    val final = awaitPointerEvent(PointerEventPass.Final)
                    if (final.changes.any { it.isConsumed }) return@awaitEachGesture
                }
            }

            // 2. A página segue o dedo até largar.
            val from = page.value
            val fromPage = selected
            val tracker = VelocityTracker()
            tracker.addPointerInputChange(claimed)
            scope.launch { page.stop() }
            dragging = true
            var beyond = false

            fun follow(x: Float) {
                val raw = from - (x - down.position.x) / width
                // Para lá das pontas, resistência do iOS.
                dragPosition = when {
                    raw < 0f -> -rubberBand(-raw * width, width) / width
                    raw > LastPage -> LastPage + rubberBand((raw - LastPage) * width, width) / width
                    else -> raw
                }
                val past = abs(dragPosition - fromPage) > CycloMotion.PageSwipeThreshold
                if (past != beyond) {
                    beyond = past
                    CycloHaptics.thresholdCrossed(view, past)
                }
            }
            follow(claimed.position.x)
            var completed = true
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null) {
                    completed = false
                    break
                }
                change.consume()
                if (!change.pressed) break
                tracker.addPointerInputChange(change)
                follow(change.position.x)
            }
            // Velocidade em páginas por segundo (positiva = para a página seguinte).
            val velocity = if (completed) -tracker.calculateVelocity().x / width else 0f
            // Um gesto muda no máximo para a vizinha (a da direita ou a da esquerda de onde começou).
            val target = when {
                !completed -> fromPage
                abs(velocity) > CycloMotion.PageFlingVelocity -> fromPage + if (velocity > 0f) 1 else -1
                else -> dragPosition.roundToInt()
            }.coerceIn((fromPage - 1).coerceAtLeast(FeedPage), (fromPage + 1).coerceAtMost(LastPage))
            val release = dragPosition
            scope.launch {
                page.snapTo(release)
                dragging = false
                settleTo(target, velocity)
            }
        }
    }

    val background = rememberBackdropLayer()
    val pages = rememberBackdropLayer()
    val saveable = rememberSaveableStateHolder()
    // Uma página só existe enquanto se vê (ou é a escolhida); o estado dela (scroll) guarda-se.
    val feedInView by remember { derivedStateOf { selected == FeedPage || position() < 0.999f } }
    val savedInView by remember { derivedStateOf { selected == SavedPage || abs(position() - SavedPage) < 0.999f } }
    // Cyclo 3.1 (desempenho): depois da entrada do Feed, as duas páginas ficam compostas (só a que se
    // vê se desenha: a outra tem opacidade 0, ver sideBySidePage). Antes cada swipe compunha a página
    // de chegada de raiz (o Feed com os gráficos todos), e o primeiro fotograma do deslize perdia-se.
    var bothComposed by remember { mutableStateOf(false) }
    // Cyclo 3.2.6: compor a outra página é um fotograma pesado; com o dedo no ecrã (ou o scroll
    // ainda a deslizar logo depois de o levantar) via-se um soluço. Espera pelo ecrã parado.
    var fingerDown by remember { mutableStateOf(false) }
    var touches by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        snapshotFlow { reveal.progress(FeedRevealItems.Count - 1) >= 1f }.first { it }
        delay(KeepPagesAfterRevealMs)
        while (true) {
            snapshotFlow { fingerDown }.first { !it }
            val seen = touches
            delay(QuietBeforeComposeMs)
            if (!fingerDown && touches == seen) break
        }
        bothComposed = true
    }
    // Só observa os toques (passagem Initial, sem consumir: os botões continuam a receber o mesmo toque).
    val touchWatch = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            touches++
            fingerDown = true
            // Um toque com o teclado da pesquisa aberto: arrastar não conta, nem um gesto que o sistema
            // leva (o voltar pela borda chega já consumido).
            search.touched = false
            var tap = search.focused && !search.scrolling()
            try {
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.any { it.isConsumed || (it.position - down.position).getDistance() > viewConfiguration.touchSlop }) tap = false
                } while (event.changes.any { it.pressed })
                if (tap && !search.touched) {
                    if (search.noResults) search.cancel() else focusManager.clearFocus()
                }
            } finally {
                fingerDown = false
            }
        }
    }
    // Sem animações as páginas não deslizam (só o fade): a escondida ficaria por cima da outra, no
    // mesmo sítio, e apanharia os toques. Aí só existe a que se vê, como antes.
    val keepBoth = bothComposed && effects.animationsEnabled
    val showFeed = keepBoth || feedInView
    val showSaved = keepBoth || savedInView

    // O que a fila de baixo é, para a passagem para a página de cima (CoverChrome).
    val coverChrome = LocalCoverChrome.current
    val latestActions by rememberUpdatedState(actions)
    // O "+" roda até ser um X com a mola do menu que abre, e volta com ela.
    val adding = animateFloatAsState(
        targetValue = if (addMenuOpen || describe.isOpen) 1f else 0f,
        animationSpec = if (addMenuOpen) CycloMotion.MenuOpenSpring else CycloMotion.MenuCloseSpring,
        label = "adding",
    )
    val chromeState = remember {
        MainChromeState(
            tab = { MainTab.entries[selected.coerceIn(FeedPage, LastPage)] },
            position = position,
            onSelect = ::selectTab,
            onSettings = {
                focusManager.clearFocus()
                latestActions.onOpenSettings()
            },
            // Com a caixa de descrever aberta, este botão é o X dela.
            onAdd = { if (describe.isOpen) describe.cancel() else addMenuOpen = !addMenuOpen },
            adding = { adding.value },
        )
    }
    SideEffect { coverChrome?.main = chromeState }
    val screenHeight = remember { floatArrayOf(0f) }

    Box(modifier = modifier.fillMaxSize().then(touchWatch)) {
        // O fundo e as páginas são a parte da fita que sobe quando outra página abre por baixo delas;
        // as faixas e a fila de baixo ficam no sítio.
        Box(
            modifier = Modifier.fillMaxSize().graphicsLayer {
                screenHeight[0] = size.height
                if (effects.animationsEnabled) translationY = -covered() * size.height
            },
        ) {
        // Fundo e brilho: o que está por baixo de tudo.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .backdropSource(background)
                .background(CycloColors.Background),
        ) {
            FeedTopGlow(
                growth = glow,
                pulse = pagePulse,
                sky = { SkyColors(skyTop, skyBase) },
                saved = { position().coerceIn(0f, 1f) },
            )
        }

        CompositionLocalProvider(LocalBackdrop provides Backdrop.of(background), LocalPageSwipeExclusions provides swipeExclusions) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .backdropSource(pages)
                    .padding(top = topExtra)
                    .onGloballyPositioned { swipeCoordinates[0] = it }
                    .then(swipe)
                    .trackChromeHide(chromeHide),
            ) {
                if (showFeed) {
                    MainPage(index = FeedPage, position = position, animationsEnabled = effects.animationsEnabled, active = selected == FeedPage) {
                        saveable.SaveableStateProvider("feed") {
                            FeedScreen(
                                now = now,
                                greeting = phase.greeting,
                                routines = data.routines,
                                dailyLog = dailyLog,
                                history = history,
                                age = data.age,
                                chronotype = data.chronotype,
                                fallAsleep = data.fallAsleep,
                                feedOrder = data.feedOrder,
                                reveal = reveal,
                                bottomReserve = bottomReserve,
                                wakeShadow = skyBase,
                                wakeRim = skyTop,
                                onEditRoutine = actions.onEditRoutine,
                                onAddWakeWidget = actions.onAddWakeWidget,
                                onAddToClock = actions.onAddToClock,
                                onCaffeineChange = actions.onCaffeineChange,
                                onWaterChange = actions.onWaterChange,
                                onToggleFactor = actions.onToggleFactor,
                                onMoodChange = actions.onMoodChange,
                                onReorder = actions.onReorderFeed,
                                isCurrentPage = selected == FeedPage,
                                promptMemory = promptMemory,
                                bedtimeReminderOn = bedtimeReminderOn,
                                hydrationReminderOn = hydrationReminderOn,
                                onLogSleep = actions.onLogSleep,
                                onDismissPrompt = actions.onDismissPrompt,
                                onTurnOnBedtimeReminder = actions.onTurnOnBedtimeReminder,
                                onTurnOnHydrationReminder = actions.onTurnOnHydrationReminder,
                            )
                        }
                    }
                }
                if (showSaved) {
                    MainPage(index = SavedPage, position = position, animationsEnabled = effects.animationsEnabled, active = selected == SavedPage) {
                        saveable.SaveableStateProvider("saved") {
                            SavedRoutinesScreen(
                                routines = data.routines,
                                query = query,
                                onQueryChange = { query = it },
                                onSearchEnter = { hasResults ->
                                    // Enter sem resultados: a caixa limpa-se e voltam todas as rotinas.
                                    if (!hasResults) closeSearch()
                                },
                                emptyReveal = savedEmptyReveal,
                                onEmptyShown = onSavedEmptyShown,
                                inView = savedInView,
                                bottomReserve = bottomReserve,
                                cardButtons = data.cardButtons,
                                onDelete = actions.onDeleteRoutine,
                                onEdit = actions.onEditRoutine,
                                onToggleActive = actions.onToggleRoutine,
                                onAddWidget = actions.onAddWidget,
                                onAddToClock = actions.onAddToClock,
                                onArchive = actions.onArchiveRoutine,
                                onReorder = actions.onReorderRoutines,
                                searchState = search,
                                restoredId = if (describedId != -1L) describedId else restoredId,
                                describe = describe,
                                describeMaxHeight = describeMaxHeight,
                                onUndoCreate = actions.onUndoSpoken,
                                covered = covered,
                            )
                        }
                    }
                }
            }
        }

            // Ao subir, o fim da página leva a sombra que a faixa de baixo lhe dava parada: um cartão
            // a meio apaga-se, em vez de acabar cortado a direito.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(BottomFadeHeight)
                    .graphicsLayer { alpha = (covered() * screenHeight[0] / size.height).coerceIn(0f, 1f) }
                    .background(PageEndShade),
            )
        }

        CompositionLocalProvider(LocalBackdrop provides Backdrop.of(background, pages)) {
            MainEdgeFades(topExtra = topExtra, modifier = Modifier.coverChromeHidden())

            val addLabel = stringResource(if (addMenuOpen || describe.isOpen) R.string.close else R.string.main_add_routine)
            val settingsLabel = stringResource(R.string.main_settings)
            val feedTabLabel = stringResource(R.string.main_tab_feed)
            val savedTabLabel = stringResource(R.string.main_tab_saved)
            MainBottomBar(
                settingsLabel = settingsLabel,
                onSettings = chromeState.onSettings,
                addLabel = addLabel,
                onAdd = chromeState.onAdd,
                adding = chromeState.adding,
                describe = describe,
                addModifier = Modifier.onGloballyPositioned { addBounds[0] = it.boundsInWindow() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = bottomInset)
                    .coverChromeHidden()
                    .staggeredReveal(reveal, FeedRevealItems.NavigationBar, rise = CycloMotion.FeedRevealRise * 2)
                    .chromeHidden(chromeHide),
            ) { fold ->
                MainNavigationBar(
                    selected = tab,
                    pagePosition = position,
                    onSelect = { if (!describe.isOpen) selectTab(it) },
                    // Lembrada: uma lista nova a cada escrita de dados recompunha a barra.
                    descriptions = remember(feedTabLabel, savedTabLabel) { listOf(feedTabLabel, savedTabLabel) },
                    fold = fold,
                )
            }

            // action-menu-from-add-routine (8004:217; no Figma só como componente): 15 dp acima da fila de
            // baixo, alinhado pela direita do "+", a crescer a partir dele.
            AnchoredMenuHost(
                visible = addMenuOpen,
                anchor = { addBounds[0] },
                onDismiss = { addMenuOpen = false },
                bottomMargin = bottomInset + NavigationBarHeight + CycloDimens.Spacing +
                    if (messageShown) CycloDimens.InputHeight + CycloDimens.Spacing else 0.dp,
                alignEnd = true,
            ) {
                // Cada opção com a sua ação. "Add from archive" só com rotinas no arquivo; a lista fica a do
                // momento em que o menu abriu, para ele não mudar de tamanho a fechar.
                val hasArchive = remember { data.archived.isNotEmpty() }
                val options = listOfNotNull(
                    R.string.add_menu_create to actions.onCreateRoutine,
                    R.string.describe_routine to describe::start,
                    (R.string.add_menu_from_archive to actions.onOpenArchive).takeIf { hasArchive },
                )
                val labels = options.map { stringResource(it.first) }
                CycloActionMenu(
                    items = remember(labels) { labels.map { ActionMenuItem(it) } },
                    selectedIndex = -1,
                    onItemClick = { index ->
                        addMenuOpen = false
                        focusManager.clearFocus()
                        options[index].second()
                    },
                )
            }

        }
    }
}

/**
 * Uma das duas páginas: desliza com a posição (a outra entra ao lado) e escurece um pouco enquanto
 * sai. Sem animações, só o fade. Fora de vista, sai do alcance do TalkBack.
 */
@Composable
private fun MainPage(
    index: Int,
    position: () -> Float,
    animationsEnabled: Boolean,
    active: Boolean,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .sideBySidePage(index, position, animationsEnabled)
            .then(if (active) Modifier else Modifier.clearAndSetSemantics { }),
    ) {
        content()
    }
}

private val PageEndShade = Brush.verticalGradient(listOf(Color.Transparent, CycloColors.Background))

/** Quanto depois da entrada do Feed a outra página passa a ficar composta (com tudo parado). */
private const val KeepPagesAfterRevealMs = 1_500L

/** Quanto tempo sem dedo no ecrã antes de compor a outra página (o fim de um lançamento do scroll). */
private const val QuietBeforeComposeMs = 800L

/** A pílula esticada (e o brilho encolhido) a meio da passagem entre as duas páginas: 0 a 1. */
internal fun pageStretch(p: Float): Float = kotlin.math.sin(p.coerceIn(0f, LastPage.toFloat()) * kotlin.math.PI.toFloat())

/**
 * O limiar do swipe, em múltiplos do touch slop: maior do que o dos filhos com gestos horizontais
 * (o medidor de emoções), para eles ganharem quando o gesto começa neles.
 */
private const val SwipeSlopFactor = 1.5f

/** O swipe só começa quando o movimento é pelo menos isto mais horizontal do que vertical. */
private const val HorizontalDominance = 1.2f

