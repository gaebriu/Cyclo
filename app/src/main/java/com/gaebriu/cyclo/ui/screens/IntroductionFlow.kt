package com.gaebriu.cyclo.ui.screens

import kotlin.math.roundToInt
import kotlin.math.floor
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.core.tween
import com.gaebriu.cyclo.ui.main.MainEdgeFades
import com.gaebriu.cyclo.ui.components.CycloProgressBar
import androidx.compose.foundation.layout.BoxWithConstraints
import com.gaebriu.cyclo.ui.scroll.cycloVerticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Alignment
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import android.os.SystemClock
import android.view.accessibility.AccessibilityManager
import com.gaebriu.cyclo.ui.keyboard.rememberIsKeyboardOpen
import com.gaebriu.cyclo.ui.theme.CycloSprings
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.gaebriu.cyclo.R
import com.gaebriu.cyclo.data.CardAction
import com.gaebriu.cyclo.data.OnboardingReminders
import com.gaebriu.cyclo.data.RoutineDraft
import com.gaebriu.cyclo.data.routineNameToSave
import com.gaebriu.cyclo.reminder.BedtimeReminder
import com.gaebriu.cyclo.reminder.LogSleepReminder
import com.gaebriu.cyclo.reminder.HydrationReminder
import com.gaebriu.cyclo.ui.effects.LocalCoverDrag
import com.gaebriu.cyclo.ui.main.LocalCoverChrome
import com.gaebriu.cyclo.ui.main.PublishTopChrome
import com.gaebriu.cyclo.ui.main.TopChromeState
import com.gaebriu.cyclo.ui.main.coverChromeHidden
import com.gaebriu.cyclo.ui.components.MorphGlyphs
import com.gaebriu.cyclo.ui.components.rememberPressState
import com.gaebriu.cyclo.ui.components.IconMotion
import com.gaebriu.cyclo.ui.components.IconMotionStyle
import com.gaebriu.cyclo.ui.components.MaxRoutineNameLength
import com.gaebriu.cyclo.ui.effects.Backdrop
import com.gaebriu.cyclo.ui.effects.BackGestureVelocity
import com.gaebriu.cyclo.ui.effects.LocalBackdrop
import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import com.gaebriu.cyclo.ui.effects.VisualEffects
import com.gaebriu.cyclo.ui.effects.backdropSource
import com.gaebriu.cyclo.ui.effects.rememberBackdropLayer
import androidx.compose.foundation.layout.statusBars


import com.gaebriu.cyclo.ui.effects.stripPage
import com.gaebriu.cyclo.ui.haptics.CycloHaptics
import com.gaebriu.cyclo.ui.notifications.NotificationAccess
import com.gaebriu.cyclo.ui.routine.RepeatOption
import com.gaebriu.cyclo.ui.routine.rememberRepeatSelection
import com.gaebriu.cyclo.ui.theme.CycloColors
import com.gaebriu.cyclo.ui.theme.CycloDimens
import com.gaebriu.cyclo.ui.theme.CycloMotion
import com.gaebriu.cyclo.ui.theme.rubberBand
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Para que serve o fluxo: o tutorial (Introduction 0 a 7) ou criar/editar uma rotina (2 a 5). */
enum class IntroductionMode { Tutorial, Editor }

/** O último passo do tutorial (Introduction 7). */
private const val TutorialStepCount = 7

/** Introduction 6 (Beta 2.3): os lembretes, só no tutorial. Passar dele guarda a rotina. */
private const val NotificationsStep = 6

/** Primeiro e último passo do editor de rotinas (Introduction 2 a 5). */
private const val EditorFirstStep = 2
private const val LastRoutineStep = 5

/**
 * Quanto da página seguinte já se vê (fração do ecrã) quando o ícone dela entra: o topo do ícone está a
 * 117 dp do topo da página, é aqui que ele aparece no fundo do ecrã.
 */
private const val IconShowsAt = 0.15f

/** A menos disto do sítio, a página já se dá por parada: um toque é para ela, não para a agarrar. */
private const val CatchMinOffset = 0.02f

/** Depois de uma interação, o indicador volta a oscilar ao fim disto (ms, com o dedo já levantado). */
private const val GuideResumeMs = 1200L

/** A demonstração: quanto a página sobe (fração do ecrã, ~38 dp) e quanto tempo fica lá (ms). */
private const val GuidePeek = 0.045f
private const val GuidePeekHoldMs = 120L

/** De quanto em quanto tempo se volta a ver se já se pode mostrar a demonstração (ms). */
private const val GuideCheckMs = 400L

/**
 * Os tempos parados (ms) antes de cada demonstração numa página: a primeira (o Introduction 0 conta
 * a entrada do "Hello!"; o 1 dá tempo para ler), e depois mais espaçadas. Nunca mais de três.
 */
private fun guideDelays(step: Int): List<Long> = when (step) {
    0 -> listOf(6_500L, 16_000L, 30_000L)
    1 -> listOf(14_000L, 20_000L, 34_000L)
    else -> listOf(8_000L, 18_000L, 32_000L)
}

/**
 * Fluxo dos ecrãs de introdução, usado de duas formas ([mode]).
 *
 * **Navegação (tutorial e editor).** As páginas são uma fita vertical ([stripPage]), numa só posição
 * contínua ([PagePosition]): a que entra empurra a que sai, sem se sobreporem. O ecrã não muda, só o
 * conteúdo dele: sai por cima e o seguinte entra por baixo (a voltar, ao contrário). O dedo leva a
 * fita e, ao largar, a mola dos ecrãs ([CycloMotion.ScreenRiseSpring]) acaba o caminho a partir da
 * velocidade do dedo ([introSwipeDecision]). Cada gesto avança UMA página e pára sempre numa; um gesto
 * incompleto volta. Agarrar a meio continua de onde está. Para lá das pontas, resistência
 * ([rubberBand]). Quem tem o gesto (scroll, rodas, menus) está em [IntroSwipe]. TODAS as mudanças de
 * passo passam por [navigate] (gesto, botões, TalkBack, voltar do sistema): o nome por omissão e a
 * gravação ficam lá.
 *
 * **O que é fixo** (redesign 3.4, fase 2): a barra de progresso, as faixas das bordas, o indicador do
 * gesto e os botões. São sempre os mesmos elementos, nunca andam com as páginas: transformam-se com a
 * posição delas ([CycloProgressBar], [SwipeHint], [IntroButtons]).
 *
 * **Tutorial** (Introduction 0 a 7):
 * - O 0 tem o "swipe up to get started"; o brilho apaga-se no sítio enquanto a saudação sobe.
 * - O 1 tem o "swipe up to continue" e nenhum botão: volta-se ao 0 a deslizar para baixo ou com o
 *   voltar do sistema. Do 2 ao 5 há back-b e next-b; no 6, back-b e done-b.
 * - Passar do 6 (o "Done" ou o gesto) guarda a rotina, o tutorial e os lembretes numa só escrita
 *   ([onSave]) enquanto o 7 sobe; se falhar, o 7 volta a descer (o erro aparece com "Try again").
 * - No 7 ("You're all set!") não há barra nem botões, os gestos ficam bloqueados e no fim das
 *   animações chama [onFinished].
 *
 * **Editor** (criar ou editar uma rotina, Introduction 2 a 5):
 * - No primeiro passo, o back-b é um close-b ([onClose]) e o gesto para baixo leva o editor inteiro
 *   a descer com o dedo ([LocalCoverDrag]).
 * - Só o done-b guarda, nunca o gesto. Está no último passo e, a editar uma rotina guardada, em
 *   qualquer passo com mudanças por guardar. Guarda e fecha; se falhar, o editor fica aberto.
 *
 * Em ambos:
 * - Com um menu aberto (repetição), voltar fecha o menu e as páginas não se mexem.
 * - Sem animações no sistema, os movimentos passam a fades.
 * - Nome da rotina vazio (ou só espaços): ao passar do Introduction 3 guarda "Routine [Nº]" em
 *   segundo plano, sem o mostrar na caixa. O Introduction 4 já mostra o nome guardado.
 *
 * @param initial o que a rotina já tem, ao editar (null ao criar).
 * @param nextRoutineNumber o número que a próxima rotina vai ter (as já guardadas + 1).
 * @param onSave guarda a rotina (no tutorial, com os lembretes do Introduction 6; no editor, null);
 *        chama onSaved quando a escrita correu bem, ou onFailed se falhou.
 * @param onFinished tutorial: fim do Introduction 7. Editor: a rotina foi guardada.
 * @param notifications a autorização de notificações (tutorial: os interruptores do Introduction 6).
 * @param onClose editor: o close-b.
 * @param cardButtons os botões do cartão das rotinas, para a pré-visualização do widget (Introduction 5).
 */
@Composable
fun IntroductionFlow(
    onSave: (draft: RoutineDraft, reminders: OnboardingReminders?, onSaved: () -> Unit, onFailed: () -> Unit) -> Unit,
    onFinished: () -> Unit,
    cardButtons: List<CardAction>,
    modifier: Modifier = Modifier,
    mode: IntroductionMode = IntroductionMode.Tutorial,
    initial: RoutineDraft? = null,
    nextRoutineNumber: Int = 1,
    onClose: () -> Unit = {},
    onAddWidget: () -> Unit = {},
    notifications: NotificationAccess? = null,
) {
    val effects = LocalVisualEffects.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val isEditor = mode == IntroductionMode.Editor

    // Primeira página empilhada: a 1 no tutorial, a 2 no editor.
    val firstPage = if (isEditor) EditorFirstStep else 1
    // Cyclo 3.2.9: a editar uma rotina guardada, o editor acaba no Introduction 4 (o 5, o widget, só
    // aparece no tutorial e ao criar uma rotina nova).
    val editorLastStep = if (initial != null) LastRoutineStep - 1 else LastRoutineStep
    val lastStep = if (isEditor) editorLastStep else TutorialStepCount
    // A página com o "Done" (done-b): a última do editor, o Introduction 6 no tutorial.
    val doneStep = if (isEditor) editorLastStep else NotificationsStep
    var step by rememberSaveable { mutableIntStateOf(if (isEditor) EditorFirstStep else 0) }

    // Beta 3.1: os ícones com holofote entram só ao AVANÇAR: voltar atrás, o gesto de voltar e recriar
    // a atividade não repetem nada. No editor, abrir conta como avançar para o primeiro passo (o sol
    // entra com o editor a subir). Entram quando aparecem no fundo do ecrã, com o dedo ainda a levar a
    // página: ao mudar o passo, já à vista, davam um salto.
    var enteredIcon by rememberSaveable { mutableIntStateOf(if (isEditor) EditorFirstStep - 1 else step) }
    val iconMotions = remember {
        mapOf(
            1 to IconMotionStyle.Rest,
            2 to IconMotionStyle.Dawn,
            3 to IconMotionStyle.Tag,
            4 to IconMotionStyle.Page,
            5 to IconMotionStyle.Assemble,
            6 to IconMotionStyle.Chime,
        ).mapValues { (_, style) -> IconMotion(style, scope, view) }
    }
    // O holofote da página à vista respira devagar (só o dela).
    LaunchedEffect(step) {
        iconMotions.forEach { (page, motion) -> motion.breathing.value = page == step }
    }
    fun nudgeIcon(page: Int) {
        if (effects.animationsEnabled && step == page) iconMotions[page]?.nudge()
    }

    // Hora de acordar escolhida no Introduction 2 (06:00 é o que está no design).
    var wakeHour by rememberSaveable { mutableIntStateOf(initial?.wakeHour ?: 6) }
    var wakeMinute by rememberSaveable { mutableIntStateOf(initial?.wakeMinute ?: 0) }
    // Ao editar, a hora já foi escolhida: o "Scroll or tap to interact" não aparece.
    var timeChanged by rememberSaveable { mutableStateOf(initial != null) }

    // routineName: o que está na caixa do Introduction 3 (o que o utilizador escreveu ou ditou ali, ou
    // mudou no Introduction 4; o "Routine [Nº]" automático nunca entra aqui).
    // savedRoutineName: o nome final, guardado em segundo plano; é o que o Introduction 4 mostra e edita.
    var routineName by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var savedRoutineName by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    val defaultRoutineName = stringResource(R.string.routine_default_name, nextRoutineNumber)

    // Quando a repetição fica pelo menu do Introduction 4.
    val repeat = rememberRepeatSelection(
        option = initial?.repeat ?: RepeatOption.JustOnce,
        daysMask = initial?.daysMask ?: 0,
    )

    // O calendário (Introduction 4) mexe-se ao abrir o "When to show" ou a escolha dos dias.
    LaunchedEffect(repeat) {
        snapshotFlow { repeat.isMenuOpen || repeat.isSheetOpen }.collect { open -> if (open) nudgeIcon(4) }
    }

    // Enquanto a rotina está a ser guardada, nada volta a guardar nem as páginas se mexem.
    var saving by remember { mutableStateOf(false) }

    // Introduction 6: os lembretes que o utilizador ligou (começam desligados). Mostram-se ligados
    // só com as notificações autorizadas; é isso que se guarda ao passar dele.
    var bedtimeWanted by rememberSaveable { mutableStateOf(false) }
    var logSleepWanted by rememberSaveable { mutableStateOf(false) }
    var hydrationWanted by rememberSaveable { mutableStateOf(false) }
    val bedtimeShown = bedtimeWanted && notifications?.isAllowed(BedtimeReminder.ChannelId) == true
    val logSleepShown = logSleepWanted && notifications?.isAllowed(LogSleepReminder.ChannelId) == true
    val hydrationShown = hydrationWanted && notifications?.isAllowed(HydrationReminder.ChannelId) == true
    // Sempre os atuais: o gesto (lembrado uma vez) também guarda, e ficava com os da primeira composição.
    val reminders by rememberUpdatedState(OnboardingReminders(bedtime = bedtimeShown, logSleep = logSleepShown, hydration = hydrationShown))

    /**
     * Um interruptor do Introduction 6. Desligar é logo. Ligar: já autorizado, liga; sem
     * autorização, abre o pedido nativo do Android (sempre que o sistema o deixa mostrar) e só liga
     * se for aceite, com o háptico de ligar nesse momento. Recusado: fica desligado, sem mensagens.
     */
    fun toggleReminder(channelId: String, shown: Boolean, setWanted: (Boolean) -> Unit) {
        if (shown) {
            setWanted(false)
            return
        }
        val access = notifications ?: return
        val askedSystem = !access.isAllowed(channelId)
        access.request(channelId) { allowed ->
            if (!allowed) return@request
            setWanted(true)
            nudgeIcon(NotificationsStep)
            if (askedSystem) CycloHaptics.toggle(view, true)
        }
    }

    // Guarda o nome: o que foi escrito; se estiver vazio, o que já estava guardado; se também, "Routine [Nº]".
    fun commitRoutineName(typed: String) {
        savedRoutineName = routineNameToSave(typed, savedRoutineName, defaultRoutineName, MaxRoutineNameLength)
    }

    // A editar uma rotina já guardada, o done-b aparece em qualquer passo com mudanças por guardar.
    // Compara a rotina que uma gravação escreveria AGORA com a que o editor abriu ([savedDraft]), não
    // os toques: voltar a pôr o valor de antes esconde-o. Um estado derivado: só recompõe quando
    // muda de lado.
    val savedDraft = remember { initial }
    val unsaved by remember(defaultRoutineName) {
        derivedStateOf {
            val original = savedDraft ?: return@derivedStateOf false
            val name = routineNameToSave(routineName, savedRoutineName, defaultRoutineName, MaxRoutineNameLength)
            !RoutineDraft(name, wakeHour, wakeMinute, repeat.option, repeat.daysMask).sameAs(original)
        }
    }

    val pages = remember { PagePosition(step.toFloat(), scope) }
    val position: () -> Float = { pages.value }
    val pageSpring = CycloMotion.ScreenRiseSpring
    // A demonstração do gesto (só no tutorial, parado): a página à vista sobe um pouco e volta, no
    // sentido do gesto (fração da altura).
    val peek = remember { Animatable(0f, visibilityThreshold = CycloMotion.PageThreshold) }
    val shownPosition: () -> Float = { pages.value + peek.value }

    // A posição que os elementos fixos leem para se transformarem (sem animações completas, com fades).
    val chromePosition = position

    // A barra de progresso: a primeira página já conta (1 de N) e a última com "Done" enche-a.
    val firstCounted = firstPage - 1
    val countedPages = doneStep - firstCounted
    val progress: () -> Float = { ((chromePosition() - firstCounted) / countedPages).coerceIn(1f / countedPages, 1f) }

    // O ícone da página que está a chegar, ao avançar; o da que fica para trás acaba sem cortes.
    LaunchedEffect(effects.animationsEnabled) {
        snapshotFlow { floor(pages.value + 1f - IconShowsAt).toInt() }.collect { arriving ->
            if (arriving > enteredIcon) iconMotions[arriving]?.enter(full = effects.animationsEnabled)
            enteredIcon = arriving
        }
    }
    LaunchedEffect(step) {
        iconMotions.forEach { (page, motion) -> if (page < step) motion.settle() }
    }

    // Ao mudar de passo, o teclado e os menus fecham.
    LaunchedEffect(step) {
        focusManager.clearFocus()
        repeat.closeOverlays()
    }

    /** Introduction 6 → 7: o 7 sobe já, enquanto se guarda; se falhar, volta a descer. */
    fun saveTutorial(velocity: Float) {
        if (saving) return
        commitRoutineName(savedRoutineName)
        saving = true
        pages.springTo(TutorialStepCount.toFloat(), pageSpring, velocity)
        onSave(
            RoutineDraft(savedRoutineName, wakeHour, wakeMinute, repeat.option, repeat.daysMask),
            reminders,
            {
                saving = false
                step = TutorialStepCount
            },
            {
                saving = false
                pages.springTo(NotificationsStep.toFloat(), pageSpring)
            },
        )
    }

    /**
     * Editor: o done-b. O editor fecha logo que a rotina fica guardada (também se só correr bem no
     * "Try again"); se falhar, fica aberto com as mudanças.
     */
    fun saveEditor() {
        if (saving) return
        commitRoutineName(routineName)
        saving = true
        onSave(
            RoutineDraft(savedRoutineName, wakeHour, wakeMinute, repeat.option, repeat.daysMask),
            null,
            {
                // saving fica ligado: o botão não volta a gravar enquanto o editor desce com ele.
                CycloHaptics.confirm(view)
                onFinished()
            },
            { saving = false },
        )
    }

    val canForward: () -> Boolean = {
        if (isEditor) step < editorLastStep else step < TutorialStepCount
    }
    val canBack: () -> Boolean = {
        if (isEditor) step > EditorFirstStep else step in 1 until TutorialStepCount
    }
    val canNavigate: () -> Boolean = {
        !saving && !repeat.isOverlayOpen && !(!isEditor && step == TutorialStepCount)
    }

    /**
     * A ÚNICA forma de mudar de passo (gesto, indicador, TalkBack, voltar do sistema). [direction]
     * 1 = seguinte, -1 = anterior; [velocity] a do gesto (páginas/s); sem gesto, a mola
     * continua com a que as páginas já levam.
     */
    fun navigate(direction: Int, velocity: Float = pages.velocity) {
        if (!canNavigate()) return
        if (direction > 0) {
            if (!canForward()) return
            when {
                !isEditor && step == NotificationsStep -> {
                    saveTutorial(velocity)
                    return
                }
                // Nome vazio: fica "Routine [Nº]" guardado em segundo plano, sem aparecer na caixa.
                step == 3 -> commitRoutineName(routineName)
                step == 4 -> commitRoutineName(savedRoutineName)
            }
            step += 1
        } else {
            if (!canBack()) return
            step -= 1
        }
        pages.springTo(step.toFloat(), pageSpring, velocity)
    }

    // A guia do gesto (beta-3.2). Qualquer toque ou letra conta como interação: o indicador pára de
    // oscilar logo e só volta [GuideResumeMs] depois; a demonstração conta o tempo parado.
    var touching by remember { mutableStateOf(false) }
    var guideIdle by remember { mutableStateOf(true) }
    val lastInteraction = remember { longArrayOf(SystemClock.uptimeMillis()) }
    val resumeGuide = remember { arrayOfNulls<Job>(1) }
    fun interacted() {
        lastInteraction[0] = SystemClock.uptimeMillis()
        guideIdle = false
        resumeGuide[0]?.cancel()
        resumeGuide[0] = scope.launch {
            snapshotFlow { touching }.first { !it }
            delay(GuideResumeMs)
            guideIdle = true
        }
        // A demonstração a meio desce já (sem se sobrepor ao que o utilizador está a fazer).
        if (peek.value != 0f && !pages.dragging) scope.launch { peek.animateTo(0f, CycloSprings.Exit.precise) }
    }
    val keyboardOpen = rememberIsKeyboardOpen()
    val latestKeyboardOpen by rememberUpdatedState(keyboardOpen)
    val context = LocalContext.current
    val touchExploration = remember(context) {
        context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
    }
    // Parado tempo suficiente (e nada aberto): a página sobe ~4,5 % e volta, devagar. A
    // primeira vez ao fim de [guideDelays] (mais tempo no Introduction 1, que é para ler), depois com
    // intervalos maiores; no máximo três por página. Sem animações (ou com o TalkBack) não há.
    LaunchedEffect(step, effects.animationsEnabled) {
        if (isEditor || !effects.animationsEnabled || touchExploration || step == TutorialStepCount || step == doneStep) return@LaunchedEffect
        lastInteraction[0] = maxOf(lastInteraction[0], SystemClock.uptimeMillis())
        val settled = {
            !pages.dragging && !touching && !saving && !repeat.isOverlayOpen && !latestKeyboardOpen &&
                !pages.running && abs(pages.value - step) < 0.001f
        }
        for (gap in guideDelays(step)) {
            while (true) {
                val idleFor = SystemClock.uptimeMillis() - lastInteraction[0]
                if (idleFor >= gap && settled()) break
                delay((gap - idleFor).coerceAtLeast(GuideCheckMs))
            }
            peek.animateTo(GuidePeek, CycloSprings.GuidePeekRise.precise)
            delay(GuidePeekHoldMs)
            peek.animateTo(0f, CycloSprings.GuidePeekFall.precise)
            // O próximo intervalo conta a partir do fim desta.
            lastInteraction[0] = SystemClock.uptimeMillis()
        }
    }

    // O frame do Figma tem 48 dp de barra de navegação; reservamos pelo menos isso.
    val bottomInset = maxOf(
        CycloDimens.MinBottomInset,
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
    )
    // O fundo do ecrã com os botões: um toque ali é deles, mesmo com as páginas a andar.
    val density = LocalDensity.current
    val buttonsZone by rememberUpdatedState(with(density) { (bottomInset + CycloDimens.RoundButtonSize).toPx() })

    // O gesto: começa onde as páginas estão (a meio de uma mola também) e leva no máximo uma página.
    val dragFrom = remember { intArrayOf(0) }
    val dragStart = remember { floatArrayOf(0f) }
    val dragBeyond = remember { booleanArrayOf(false) }
    // Editor, primeiro passo: o que o dedo leva para baixo, para lá da primeira página, é o editor
    // inteiro (o cover do CycloApp). [coverTaken]: já se pegou nele neste gesto.
    val coverDrag = LocalCoverDrag.current
    val coverTaken = remember { booleanArrayOf(false) }
    val swipe = remember {
        IntroSwipe(object : IntroSwipe.Target {
            override fun catches(fromBottom: Float): Boolean =
                pages.running && fromBottom > buttonsZone && abs(pages.value - step) > CatchMinOffset

            override fun begin(): Boolean {
                if (!canNavigate()) return false
                // Agarradas a mais de uma página do destino (toques seguidos no "Next"): conta a mais próxima.
                if (abs(pages.value - step) > 1f) step = pages.value.roundToInt()
                dragFrom[0] = step
                dragStart[0] = pages.value
                dragBeyond[0] = false
                coverTaken[0] = false
                pages.grab()
                // A demonstração a meio desce depressa (o dedo manda a partir daqui).
                if (peek.value != 0f) scope.launch { peek.animateTo(0f, CycloSprings.Exit.precise) }
                return true
            }

            override fun drag(pages: Float) {
                val from = dragFrom[0]
                val base = dragStart[0] + pages
                // Uma página por gesto. Agarrada já para lá do limite, continua de onde está.
                val lo = minOf(if (canBack()) from - 1f else from.toFloat(), dragStart[0])
                val hi = maxOf(if (canForward()) from + 1f else from.toFloat(), dragStart[0])
                // Editor no primeiro passo, a puxar para baixo: em vez da resistência, desce o editor.
                if (isEditor && from == firstPage && base < lo && coverDrag != null && (coverTaken[0] || coverDrag.start())) {
                    coverTaken[0] = true
                    coverDrag.drag(lo - base)
                    move(lo)
                    return
                }
                if (coverTaken[0]) coverDrag?.drag(0f)
                // Para lá do que se pode, a resistência do iOS (em páginas, como o swipe do Feed). No
                // Introduction 0 não há nada para trás: o dedo a descer não mexe nada.
                val shown = when {
                    base < lo -> if (from == 0) lo else lo - rubberBand(lo - base, 1f)
                    base > hi -> hi + rubberBand(base - hi, 1f)
                    else -> base
                }
                move(shown)
                val offset = shown - from
                val past = abs(offset) > 0.5f && offset in -1f..1f && (if (offset > 0f) canForward() else canBack())
                if (past != dragBeyond[0]) {
                    dragBeyond[0] = past
                    CycloHaptics.thresholdCrossed(view, past)
                }
            }

            private fun move(to: Float) = pages.moveTo(to)

            override fun release(pagesPerSecond: Float) {
                val from = dragFrom[0]
                if (coverTaken[0]) {
                    // O editor desce até ao fim ou volta a subir; as páginas ficam onde estão.
                    coverTaken[0] = false
                    coverDrag?.release(-pagesPerSecond)
                    pages.springTo(from.toFloat(), pageSpring, 0f)
                    return
                }
                var direction = introSwipeDecision(pages.value - from, pagesPerSecond)
                if (direction > 0 && !canForward()) direction = 0
                if (direction < 0 && !canBack()) direction = 0
                // Um lançamento curto não passou o limite: o tique de "vai mudar" chega aqui.
                if (direction != 0 && !dragBeyond[0]) CycloHaptics.thresholdCrossed(view, true)
                if (direction == 0 && dragBeyond[0]) CycloHaptics.thresholdCrossed(view, false)
                if (direction != 0 && step == from && canNavigate()) {
                    navigate(direction, pagesPerSecond)
                } else {
                    // Volta ao sítio, com a velocidade do dedo.
                    pages.springTo(step.toFloat(), pageSpring, pagesPerSecond)
                }
            }
        })
    }

    // Gesto de voltar do Android: a página atual desce a seguir ao dedo (até [CycloMotion.PageBackReach])
    // e, ao largar, a mola acaba o caminho (ou volta atrás).
    PredictiveBackHandler(enabled = canBack() && !saving && !repeat.isOverlayOpen) { backProgress ->
        val from = pages.value
        val gesture = BackGestureVelocity()
        try {
            pages.grab()
            backProgress.collect { event ->
                gesture.add(event.progress)
                pages.moveTo(from - event.progress * CycloMotion.PageBackReach)
            }
            navigate(-1, -gesture.progressPerSecond * CycloMotion.PageBackReach)
        } catch (e: CancellationException) {
            pages.springTo(step.toFloat(), pageSpring, -gesture.progressPerSecond * CycloMotion.PageBackReach)
        }
    }

    // Introduction 7: os gestos de voltar ficam bloqueados.
    BackHandler(enabled = !isEditor && step == TutorialStepCount) { }

    // Com um menu aberto, voltar fecha o menu. Vem DEPOIS dos outros, por isso tem prioridade.
    BackHandler(enabled = repeat.isOverlayOpen) { repeat.closeOverlays() }

    // Cada página só existe enquanto se vê (ou é a do passo). Lido num estado derivado: a composição só
    // muda quando muda o conjunto (não a cada fotograma).
    val shownPages by remember {
        derivedStateOf(structuralEqualityPolicy()) {
            (firstPage..lastStep).filter { abs(pages.value - it) < 1f || it == step }
        }
    }
    // O Introduction 7 só começa as animações depois de assentar.
    val introduction7Settled by remember { derivedStateOf { step == TutorialStepCount && pages.value > 6.98f } }
    // Tudo pronto: a confirmação do Android quando o "You're all set!" assenta (uma vez).
    LaunchedEffect(introduction7Settled) { if (introduction7Settled) CycloHaptics.confirm(view) }

    // Os elementos fixos: do 0 para o 1 a barra abre-se; do 1 para o 2 o indicador passa a botões; ao
    // chegar à última página a seta passa a visto; do 6 para o 7 tudo volta a fechar-se.
    val beforeSeven: () -> Float = { if (isEditor) 1f else (NotificationsStep + 1f - chromePosition()).coerceIn(0f, 1f) }
    val barOpen: () -> Float = { if (isEditor) 1f else minOf(chromePosition().coerceIn(0f, 1f), beforeSeven()) }
    val buttonsOpen: () -> Float = { if (isEditor) 1f else minOf((chromePosition() - 1f).coerceIn(0f, 1f), beforeSeven()) }
    val toDone: () -> Float = { (chromePosition() - (doneStep - 1)).coerceIn(0f, 1f) }
    val toBack: () -> Float = { if (isEditor) (chromePosition() - EditorFirstStep).coerceIn(0f, 1f) else 1f }
    val saveIn by animateFloatAsState(
        targetValue = if (isEditor && unsaved) 1f else 0f,
        animationSpec = if (effects.animationsEnabled) CycloSprings.Reveal.float else CycloMotion.FadeSpring,
        label = "saveIn",
    )
    // Com a folha dos dias aberta por cima, os botões somem-se e voltam quando ela fecha.
    val withSheet by animateFloatAsState(if (repeat.isSheetOpen) 0f else 1f, CycloMotion.FadeSpring, label = "buttonsWithSheet")
    val buttonsEnabled = !saving && !repeat.isOverlayOpen && (isEditor || step in EditorFirstStep..NotificationsStep)

    // O editor abre a partir da fila de baixo do ecrã principal e fecha para lá (CoverChrome).
    val coverChrome = if (isEditor) LocalCoverChrome.current else null
    val latestOnClose by rememberUpdatedState(onClose)
    fun lead() = if (isEditor && step == EditorFirstStep) latestOnClose() else navigate(-1)
    fun advance() = if (isEditor && step == doneStep) saveEditor() else navigate(1)
    if (isEditor) {
        PublishTopChrome(
            remember {
                TopChromeState(
                    close = MorphGlyphs.CloseToDown,
                    back = MorphGlyphs.Down,
                    toBack = toBack,
                    onLeading = { if (canNavigate() || step == EditorFirstStep) lead() },
                    editor = TopChromeState.Editor(
                        toDone = toDone,
                        extraDone = { saveIn * (1f - toDone()) },
                        progress = progress,
                        onTrailing = { if (canNavigate()) advance() },
                    ),
                )
            },
        )
    }
    val fixed = if (isEditor) Modifier.coverChromeHidden() else Modifier

    // O indicador entra ao fim do "Hello!", com fade e uma subida curta.
    val hintIn = remember { Animatable(if (step == 0) 0f else 1f) }
    LaunchedEffect(Unit) {
        delay(CycloMotion.ButtonsDelayMs.toLong())
        hintIn.animateTo(1f, tween(CycloMotion.ButtonsDurationMs, easing = CycloMotion.Decelerate))
    }

    val contentTop = introContentTop()
    // O conteúdo das páginas acaba 15 dp acima dos botões.
    val contentBottom = bottomInset + CycloDimens.RoundButtonSize + CycloDimens.Spacing

    // Em ecrãs de taxa adaptável, mexer só a translação de camadas vota 60 Hz: enquanto as páginas
    // se mexem pede-se a taxa alta (como o `cover` do CycloApp); paradas, nada.
    val moving by remember { derivedStateOf { pages.dragging || pages.running } }

    val nextLabel = stringResource(R.string.next)
    val backLabel = stringResource(R.string.back)

    Box(
        modifier = modifier
            .fillMaxSize()
            .preferredFrameRate(if (moving) FrameRateCategory.High else FrameRateCategory.Default)
            .background(CycloColors.Background)
            // Vê cada toque antes de todos (passagem Initial) sem o consumir: é a interação da guia.
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    touching = true
                    interacted()
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                    } while (event.changes.any { it.pressed })
                    touching = false
                }
            }
            // Impede que os toques passem para o ecrã que está por baixo.
            .pointerInput(Unit) { detectTapGestures { } }
            // TalkBack: sem gestos, as páginas mudam pelas ações do contentor e pelo indicador.
            .semantics {
                customActions = buildList {
                    if (canForward()) add(CustomAccessibilityAction(nextLabel) { navigate(1); true })
                    if (canBack()) add(CustomAccessibilityAction(backLabel) { navigate(-1); true })
                }
            }
            .then(with(swipe) { Modifier.introSwipe() }),
    ) {
        // Duas camadas de fundo: as páginas (desfocadas pelas faixas e pelos botões de vidro) e o
        // que é fixo por cima delas. Os menus da repetição desfocam as duas. Nenhuma superfície
        // usa a camada que a contém.
        val pagesBackdrop = rememberBackdropLayer()
        val chromeBackdrop = rememberBackdropLayer()
        Box(modifier = Modifier.fillMaxSize().backdropSource(pagesBackdrop)) {
            val page: @Composable (Int, @Composable () -> Unit) -> Unit = { index, content ->
                if (index in shownPages) {
                    IntroPage(
                        index = index,
                        position = shownPosition,
                        effects = effects,
                        active = step == index,
                        top = contentTop,
                        bottom = contentBottom,
                        // O Introduction 7 é só o texto ao centro, sem scroll.
                        scrolls = index != 7,
                        content = content,
                    )
                }
            }
            if (!isEditor) {
                Introduction0Screen(
                    position = shownPosition,
                    // Já saiu: fica composto (com o relógio parado), mas não se desenha nem se lê.
                    modifier = Modifier
                        .graphicsLayer { alpha = if (pages.value >= 1f) 0f else 1f }
                        .then(if (step == 0) Modifier else Modifier.clearAndSetSemantics { }),
                )
                page(1) { Introduction1Page(iconMotion = iconMotions[1]) }
            }
            page(2) {
                Introduction2Page(
                    iconMotion = iconMotions[2],
                    wakeHour = wakeHour,
                    wakeMinute = wakeMinute,
                    hintVisible = !timeChanged,
                    onHourChange = {
                        if (it != wakeHour) {
                            wakeHour = it
                            timeChanged = true
                        }
                    },
                    onMinuteChange = {
                        if (it != wakeMinute) {
                            wakeMinute = it
                            timeChanged = true
                        }
                    },
                )
            }
            page(3) {
                Introduction3Page(
                    iconMotion = iconMotions[3],
                    name = routineName,
                    onNameChange = {
                        // A primeira letra escrita dá um toque à etiqueta.
                        if (routineName.isEmpty() && it.isNotEmpty()) nudgeIcon(3)
                        interacted()
                        routineName = it
                    },
                )
            }
            page(4) {
                Introduction4Page(
                    iconMotion = iconMotions[4],
                    name = savedRoutineName,
                    // O que se muda aqui passa também para a caixa do Introduction 3.
                    onNameChange = {
                        savedRoutineName = it
                        routineName = it
                    },
                    repeat = repeat,
                )
            }
            if (editorLastStep >= 5) page(5) {
                Introduction5Page(
                    iconMotion = iconMotions[5],
                    name = savedRoutineName.ifBlank { defaultRoutineName },
                    wakeHour = wakeHour,
                    wakeMinute = wakeMinute,
                    repeat = repeat,
                    cardButtons = cardButtons,
                    onAddWidget = onAddWidget,
                )
            }
            if (!isEditor) {
                page(6) {
                    Introduction6Page(
                        iconMotion = iconMotions[6],
                        bedtimeOn = bedtimeShown,
                        onToggleBedtime = {
                            toggleReminder(BedtimeReminder.ChannelId, bedtimeShown) { bedtimeWanted = it }
                        },
                        logSleepOn = logSleepShown,
                        onToggleLogSleep = {
                            toggleReminder(LogSleepReminder.ChannelId, logSleepShown) { logSleepWanted = it }
                        },
                        hydrationOn = hydrationShown,
                        onToggleHydration = {
                            toggleReminder(HydrationReminder.ChannelId, hydrationShown) { hydrationWanted = it }
                        },
                        asks = notifications?.isPermissionGranted() != true,
                    )
                }
                page(7) {
                    Introduction7Page(
                        active = introduction7Settled,
                        onFinished = onFinished,
                    )
                }
            }
        }

        CompositionLocalProvider(LocalBackdrop provides Backdrop.of(pagesBackdrop)) {
            Box(modifier = Modifier.fillMaxSize().backdropSource(chromeBackdrop)) {
                // As faixas das bordas: 63 dp em cima (o Introduction 0 não a tem); em baixo 94 com o
                // indicador e 120 com botões.
                val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                MainEdgeFades(
                    modifier = fixed,
                    topExtra = (statusTop - 24.dp).coerceAtLeast(0.dp),
                    topAmount = { if (isEditor) 1f else pages.value.coerceIn(0f, 1f) },
                    bottomHeight = { lerp(IntroHintBand, IntroButtonsBand, buttonsOpen()) + bottomInset - CycloDimens.MinBottomInset },
                )
                CycloProgressBar(
                    progress = progress,
                    open = barOpen,
                    description = stringResource(
                        R.string.introduction_progress,
                        (step - firstCounted).coerceIn(1, countedPages),
                        countedPages,
                    ),
                    modifier = fixed
                        .padding(top = introHeaderTop())
                        .padding(horizontal = CycloDimens.ScreenMargin)
                        .then(if (isEditor || step in 1..NotificationsStep) Modifier else Modifier.clearAndSetSemantics { }),
                )
                IntroButtons(
                    open = buttonsOpen,
                    toDone = toDone,
                    // Na última página o "Done" a mais volta a entrar no next-b, que já é ele.
                    extraDone = { saveIn * (1f - toDone()) },
                    toBack = toBack,
                    arrow = { chromePosition() >= 2f || hintClosed(buttonsOpen()) },
                    alpha = { withSheet },
                    closes = isEditor && step == EditorFirstStep,
                    finishes = step == doneStep,
                    enabled = buttonsEnabled,
                    extraEnabled = buttonsEnabled && isEditor && unsaved && step != doneStep,
                    onBack = { lead() },
                    leadingPress = coverChrome?.leading ?: rememberPressState(),
                    trailingPress = coverChrome?.trailing ?: rememberPressState(),
                    onNext = { navigate(1) },
                    onDone = { if (isEditor) saveEditor() else navigate(1) },
                    modifier = fixed.align(Alignment.BottomCenter).padding(bottom = bottomInset),
                )
                if (!isEditor) {
                    val start = stringResource(R.string.introduction_swipe_get_started)
                    val goOn = stringResource(R.string.introduction_swipe_continue)
                    SwipeHint(
                        first = start,
                        second = goOn,
                        change = { chromePosition().coerceIn(0f, 1f) },
                        // Depois do 2 não volta: no 7 os botões fecham-se sem indicador.
                        close = { if (chromePosition() >= 2f) 1f else hintClose(buttonsOpen()) },
                        description = when (step) {
                            0 -> start
                            1 -> goOn
                            else -> null
                        },
                        // No 1 em diante, a ação "Next" do TalkBack é a do contentor.
                        onNext = if (step == 0) ({ navigate(1) }) else null,
                        alpha = { hintIn.value },
                        idle = { guideIdle },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = bottomInset + HintBottomGap)
                            .graphicsLayer {
                                // Sem animações: só o fade.
                                translationY = if (effects.animationsEnabled) (1f - hintIn.value) * HintRise.toPx() else 0f
                            },
                    )
                }
            }
        }

        // Menus por cima de tudo (as páginas, a barra e os botões).
        Box(Modifier.fillMaxSize().zIndex(2f)) {
            CompositionLocalProvider(LocalBackdrop provides Backdrop.of(pagesBackdrop, chromeBackdrop)) {
                RepeatOverlays(selection = repeat, bottomMargin = bottomInset)
            }
        }
    }
}

/** A faixa de baixo com o indicador (Introduction 0 e 1) e com os botões (as outras). */
internal val IntroHintBand = 94.dp
private val IntroButtonsBand = 120.dp

/** De onde o indicador sobe ao entrar. */
private val HintRise = 24.dp

/**
 * Uma página do fluxo, na fita ([stripPage]), com um só scroll do ecrã todo (passa por baixo das
 * faixas fixas): o conteúdo começa abaixo da barra de progresso ([top]) e acaba acima dos botões ([bottom]). Só a do passo atual chega ao TalkBack.
 */
@Composable
private fun IntroPage(
    index: Int,
    position: () -> Float,
    effects: VisualEffects,
    active: Boolean,
    top: Dp,
    bottom: Dp,
    scrolls: Boolean,
    content: @Composable () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .stripPage(index, position, effects)
            .then(if (active) Modifier else Modifier.clearAndSetSemantics { }),
    ) {
        if (!scrolls) {
            Box(modifier = Modifier.fillMaxSize().padding(top = top, bottom = bottom)) { content() }
        } else Column(
            modifier = Modifier
                .fillMaxSize()
                .cycloVerticalScroll(rememberScrollState())
                // Tocar fora das caixas fecha o teclado.
                .pointerInput(Unit) { detectTapGestures { focusManager.clearFocus() } }

                // A altura da própria página (a da janela dava uns píxeis de scroll a mais, e uma página
                // que cabia ganhava um scroll "falso" que roubava o gesto às páginas).
                .heightIn(min = maxHeight)
                .padding(top = top, bottom = bottom),
        ) {
            content()
        }
    }
}

